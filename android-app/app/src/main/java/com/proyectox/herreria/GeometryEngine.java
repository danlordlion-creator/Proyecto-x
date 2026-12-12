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
        m.clearSpacingSecondCm = 0.0;
        m.countsClamped = false;

        m.frameFaceCm = (m.frameEdgeOn ? m.frameSideBIn : m.frameSideAIn) * INCH_TO_CM;
        m.frameDepthCm = (m.frameEdgeOn ? m.frameSideAIn : m.frameSideBIn) * INCH_TO_CM;

        m.infillFaceCm = (m.infillEdgeOn ? m.infillSideBIn : m.infillSideAIn) * INCH_TO_CM;
        m.infillDepthCm = (m.infillEdgeOn ? m.infillSideAIn : m.infillSideBIn) * INCH_TO_CM;

        // Material alterno (pincel intercalado y plantillas A / B)
        m.altFaceCm = (m.altEdgeOn ? m.altSideBIn : m.altSideAIn) * INCH_TO_CM;
        m.altDepthCm = (m.altEdgeOn ? m.altSideAIn : m.altSideBIn) * INCH_TO_CM;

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
            buildRectangle(m, wOut, hOut, false);
        } else if (m.shape == ProjectModel.ShapeType.DOOR3) {
            // Puerta: 2 lados + parte superior. Se calcula como un rectangulo al que se le quita la pieza de abajo;
            // el "alto" capturado es el alto real de la puerta (de piso a la parte alta del travesano).
            double f = m.frameFaceCm;
            wOut = m.isOuterMeasure ? Math.max(10.0, m.widthCm) : Math.max(10.0, m.widthCm + 2.0 * f);
            double hDoor = m.isOuterMeasure ? Math.max(10.0, m.heightCm) : Math.max(10.0, m.heightCm + f);
            m.innerWidthCm = Math.max(1.0, wOut - 2.0 * f);
            m.innerHeightCm = Math.max(1.0, hDoor - f);
            buildRectangle(m, wOut, hDoor + f, true);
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
        appendSoleras(m);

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
        List<Double> altCuts = new ArrayList<>();
        List<Double> soleraCuts = new ArrayList<>();
        for (ProjectModel.CutPiece cp : m.cutList) {
            if ("Interior".equals(cp.group)) {
                for (int i = 0; i < cp.quantity; i++) {
                    if (cp.solera) soleraCuts.add(cp.lengthCm);
                    else if (cp.alt) altCuts.add(cp.lengthCm);
                    else infillCuts.add(cp.lengthCm);
                }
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

        if (!altCuts.isEmpty()) {
            m.altStockResult = optimizeStock(
                    m,
                    "Material alterno (intercalado)",
                    m.altProfileName + " (" + m.altGauge + ")",
                    altCuts,
                    m.infillStockLenM * 100.0,
                    m.altStockPrice,
                    m.kerfMm / 10.0,
                    m.minUsableScrapCm
            );
        } else {
            m.altStockResult = null;
        }

        if (!soleraCuts.isEmpty()) {
            m.soleraStockResult = optimizeStock(
                    m,
                    "Soleras",
                    m.soleraProfileName + (m.soleraGauge == null || m.soleraGauge.isEmpty() ? "" : " (" + m.soleraGauge + ")"),
                    soleraCuts,
                    m.infillStockLenM * 100.0,
                    m.soleraStockPrice,
                    m.kerfMm / 10.0,
                    m.minUsableScrapCm
            );
        } else {
            m.soleraStockResult = null;
        }

        m.totalPurchaseCost = m.frameStockResult.purchaseCost +
                (m.infillStockResult != null ? m.infillStockResult.purchaseCost : 0.0) +
                (m.altStockResult != null ? m.altStockResult.purchaseCost : 0.0) +
                (m.soleraStockResult != null ? m.soleraStockResult.purchaseCost : 0.0);
        m.totalExtrasCost = m.consumablesCost + m.laborCost + m.paintCost;
        m.totalProjectQuote = m.totalPurchaseCost + m.totalExtrasCost;

        // Cortes reales (ingletes) de cada pieza y numeracion; no cambia largos ni costos.
        MiterGeometry.buildInnerContours(m);
        PieceNumbering.assign(m);

        if (m.shape == ProjectModel.ShapeType.CIRCLE && !m.outerSegments.isEmpty()) {
            // El aro es una sola pieza curvada: un unico numero "M1" en el dibujo y en la lista.
            m.outerSegments.get(0).number = 1;
            m.outerSegments.get(0).label = "M1";
            for (ProjectModel.CutPiece cp : m.cutList) {
                if ("Marco".equals(cp.group)) {
                    cp.number = 1;
                    cp.label = "M1";
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Material alterno: piezas por material, plantillas A / B y alternancia desde el centro
    // ------------------------------------------------------------------

    private static ProjectModel.CutPiece newInterior(ProjectModel m, boolean alt, double len, String desc,
                                                     double x1, double y1, double x2, double y2) {
        ProjectModel.CutPiece p = new ProjectModel.CutPiece("Interior",
                alt ? m.altProfileName : m.infillProfileName, 1, len, desc, x1, y1, x2, y2);
        p.alt = alt;
        return p;
    }

    private static void addListRow(ProjectModel m, boolean alt, int qty, double len, String desc) {
        if (qty <= 0) return;
        ProjectModel.CutPiece r = new ProjectModel.CutPiece("Interior",
                alt ? m.altProfileName : m.infillProfileName, qty, len, desc, 0, 0, 0, 0);
        r.alt = alt;
        m.cutList.add(r);
    }

    /** Filas de la lista de cortes para barras iguales en largo: una fila por material. */
    private static void addListRows(ProjectModel m, boolean[] alt, double len, String desc) {
        int nAlt = 0;
        for (boolean b : alt) if (b) nAlt++;
        addListRow(m, false, alt.length - nAlt, len, desc);
        addListRow(m, true, nAlt, len, desc);
    }

    /** Plantilla A (1): el centro es el redondo. Plantilla B (2): el centro es el cuadrado. */
    private static boolean templateCenterIsAlt(ProjectModel m) {
        if (m.infillRound != m.altRound) {
            boolean wantRound = (m.altTemplate == 1);
            return m.altRound == wantRound;
        }
        return m.altTemplate == 2;
    }

    /**
     * Alternancia desde el centro: la pieza central es del material 'centerAlt' y cada paso hacia
     * afuera cambia de material (con 3: S-R-S, con 5: R-S-R-S-R, ...). true = material alterno.
     */
    private static boolean[] alternation(int n, boolean centerAlt) {
        boolean[] r = new boolean[Math.max(0, n)];
        if (n <= 0) return r;
        if (n % 2 == 1) {
            int c = (n - 1) / 2;
            for (int i = 0; i < n; i++) {
                int k = Math.abs(i - c);
                r[i] = (k % 2 == 0) ? centerAlt : !centerAlt;
            }
        } else {
            for (int i = 0; i < n; i++) r[i] = (i % 2 == 0) ? centerAlt : !centerAlt;
        }
        return r;
    }

    /** Material de cada barra de una direccion segun la plantilla A / B (todo normal si no hay plantilla). */
    private static boolean[] templatePlan(ProjectModel m, int n) {
        if (m.altTemplate == 0) return new boolean[Math.max(0, n)];
        return alternation(n, templateCenterIsAlt(m));
    }

    private static double[] widthsOf(ProjectModel m, boolean[] alt) {
        double[] w = new double[alt.length];
        for (int i = 0; i < alt.length; i++) w[i] = alt[i] ? m.altFaceCm : m.infillFaceCm;
        return w;
    }

    private static boolean anyAlt(boolean[] alt) {
        for (boolean b : alt) if (b) return true;
        return false;
    }

    private static double sum(double[] v) {
        double t = 0.0;
        for (double x : v) t += x;
        return t;
    }

    /** Ancho de barra para calcular cuantas caben: el mayor de los dos materiales si hay plantilla. */
    private static double fitWidth(ProjectModel m, double barW) {
        return (m.altTemplate != 0) ? Math.max(barW, m.altFaceCm) : barW;
    }

    /**
     * Centros (desde el inicio del tramo) de barras de distinto ancho con la MISMA luz libre entre piezas
     * y contra los bordes: luz = (tramo - suma de anchos) / (n + 1). out[0] = luz.
     */
    private static double[] uniformCenters(double start, double span, double[] w, double[] gapOut) {
        int n = w.length;
        boolean equal = true;
        for (int i = 1; i < n; i++) if (w[i] != w[0]) equal = false;
        double[] c = new double[n];
        if (equal && n > 0) {
            // Mismo ancho en todas: misma formula de siempre (resultado identico al de antes).
            double gap = (span - n * w[0]) / (n + 1);
            gapOut[0] = gap;
            for (int i = 1; i <= n; i++) c[i - 1] = start + i * gap + (i - 0.5) * w[0];
            return c;
        }
        double gap = (span - sum(w)) / (n + 1);
        gapOut[0] = gap;
        double acc = 0.0;
        for (int i = 0; i < n; i++) {
            c[i] = start + gap * (i + 1) + acc + w[i] / 2.0;
            acc += w[i];
        }
        return c;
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
        int activePlaced = 0;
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
                baseWalls.add(new double[]{w.x1, w.y1, w.x2, w.y2, m.faceOf(w) * 0.5});
            }

            double[] seedPt = findSeedInOpenSpace(rawMidX, rawMidY, hw, hh, baseWalls, effHalfBar);
            double sMidX = seedPt[0];
            double sMidY = seedPt[1];

            CellRegion cell = buildConnectedCellRegion(sMidX, sMidY, hw, hh, baseWalls, effHalfBar);
            double[] spanBounds = exactEdgeSpan(cell, nx, ny, hw, hh, baseWalls, effHalfBar);
            double minSpanProj = spanBounds[0];
            double maxSpanProj = spanBounds[1];
            double rawClearSpan = Math.max(0.0, maxSpanProj - minSpanProj);

            // Pincel intercalado: se cuenta con el ancho del material mas grueso de los dos.
            double stripW = stroke.altMaterial ? Math.max(barW, m.altFaceCm) : barW;
            int maxByClear = Math.max(1, (int) Math.floor((rawClearSpan - minGap) / (stripW + minGap)));
            maxByClear = Math.min(40, maxByClear);
            if (stroke.altMaterial && maxByClear % 2 == 0) maxByClear = Math.max(1, maxByClear - 1);
            if (idx == m.activeStrokeIndex || (m.activeStrokeIndex < 0 && idx == m.customStrokes.size() - 1)) {
                activeMaxCopies = maxByClear;
            }

            int requestedCopies = Math.max(1, stroke.copies);
            int allowedCopies = Math.max(1, Math.min(Math.min(40, requestedCopies), maxByClear));
            if (stroke.altMaterial && allowedCopies % 2 == 0) allowedCopies = Math.max(1, allowedCopies - 1);

            // Material de cada poste del grupo: normal, o alternado desde el centro (pincel intercalado).
            boolean[] altOf = stroke.altMaterial ? alternation(allowedCopies, false) : new boolean[allowedCopies];
            double[] widthOf = widthsOf(m, altOf);
            double[] prefixW = new double[allowedCopies + 1];
            for (int k = 0; k < allowedCopies; k++) prefixW[k + 1] = prefixW[k] + widthOf[k];

            double totalClearForCopies = Math.max(0.0, rawClearSpan - prefixW[allowedCopies]);
            double uniformGap = totalClearForCopies / (allowedCopies + 1.0);

            boolean shortGroup = stroke.postMode != 0;
            double wantShort = Math.max(1.0, stroke.shortLenCm > 0.0 ? stroke.shortLenCm : 1.0);

            String modeLabel = isStraight ? "Recta" : "Diagonal";
            List<ProjectModel.CutPiece> strokeGenerated = new ArrayList<>();
            List<double[]> localWalls = new ArrayList<>(baseWalls);
            int placedInStroke = 0;

            for (int c = 1; c <= allowedCopies; c++) {
                if (stroke.skippedIndices.contains(c)) continue;

                boolean pieceAlt = altOf[c - 1];
                double pieceW = widthOf[c - 1];
                double pieceHalf = pieceW / 2.0;
                double pieceEffHalf = pieceHalf + kerfCm * 0.5;

                double targetProj = (allowedCopies == 1)
                        ? ((minSpanProj + maxSpanProj) * 0.5)
                        : (minSpanProj + uniformGap * c + prefixW[c - 1] + pieceHalf);

                double[] anchor = cell.findBestAnchorAtProj(targetProj, ux, uy, nx, ny, localWalls, pieceEffHalf);
                if (anchor == null) continue;

                double anchorX = anchor[0];
                double anchorY = anchor[1];

                // Postes cortos: se centran donde se dibujo el trazo (si ese punto esta libre).
                boolean shortPost = shortGroup && (stroke.postMode == 1 || (c % 2 == 0));
                if (shortPost) {
                    double shift = (ux * sMidX + uy * sMidY) - (ux * anchorX + uy * anchorY);
                    double tx = anchorX + ux * shift;
                    double ty = anchorY + uy * shift;
                    double probeS = Math.max(0.15, Math.min(pieceEffHalf * 0.45, 0.45));
                    if (Math.abs(tx) <= hw && Math.abs(ty) <= hh && !hitsWallSegments(tx, ty, localWalls, probeS)) {
                        anchorX = tx;
                        anchorY = ty;
                    }
                }

                double maxRay = Math.hypot(inW, inH) * 2.0;
                double[] leftRay = trimRayAgainstWalls(anchorX - nx * pieceEffHalf, anchorY - ny * pieceEffHalf, ux, uy, maxRay, localWalls);
                double[] centerRay = trimRayAgainstWalls(anchorX, anchorY, ux, uy, maxRay, localWalls);
                double[] rightRay = trimRayAgainstWalls(anchorX + nx * pieceEffHalf, anchorY + ny * pieceEffHalf, ux, uy, maxRay, localWalls);

                double posT = Math.min(leftRay[0], Math.min(centerRay[0], rightRay[0]));
                double negT = Math.min(leftRay[1], Math.min(centerRay[1], rightRay[1]));
                double wallAnglePosDeg = centerRay[2];
                double wallAngleNegDeg = centerRay[3];

                if (posT + negT < Math.max(pieceW * 0.5, 1.0)) continue;

                if (shortPost) {
                    // Largo pedido, repartido a los dos lados del centro; si un lado se topa, se compensa con el otro.
                    double e = Math.min(posT, wantShort / 2.0);
                    double sN = Math.min(negT, wantShort / 2.0);
                    double rem = wantShort - (e + sN);
                    if (rem > 0.0) {
                        double add = Math.min(rem, posT - e);
                        e += add;
                        rem -= add;
                        sN += Math.min(rem, negT - sN);
                    }
                    // El extremo que no llega a una pared es corte recto de 90 grados.
                    if (e < posT - 1e-6) wallAnglePosDeg = 90.0;
                    if (sN < negT - 1e-6) wallAngleNegDeg = 90.0;
                    posT = e;
                    negT = sN;
                }

                double[] clipped = clipSegmentToBox(
                        anchorX - ux * negT, anchorY - uy * negT,
                        anchorX + ux * posT, anchorY + uy * posT,
                        -hw, hw, -hh, hh
                );
                if (clipped == null) continue;

                double sx = clipped[0], sy = clipped[1], ex = clipped[2], ey = clipped[3];
                double centerLen = Math.hypot(ex - sx, ey - sy);
                if (centerLen < 0.8) continue;

                double tipExtraA = (wallAngleNegDeg < 89.0) ? (pieceHalf / Math.tan(Math.toRadians(wallAngleNegDeg))) : 0.0;
                double tipExtraB = (wallAnglePosDeg < 89.0) ? (pieceHalf / Math.tan(Math.toRadians(wallAnglePosDeg))) : 0.0;
                double realCutLen = centerLen + Math.max(0.0, tipExtraA) + Math.max(0.0, tipExtraB);

                String pieceDesc = String.format(Locale.US,
                        "Ext. A: %.1f deg tubo (%.1f deg tronz.) | Ext. B: %.1f deg tubo (%.1f deg tronz.) [%s #%d]",
                        wallAngleNegDeg, Math.abs(90.0 - wallAngleNegDeg),
                        wallAnglePosDeg, Math.abs(90.0 - wallAnglePosDeg),
                        shortPost ? (modeLabel + " corta") : modeLabel, idx + 1);

                ProjectModel.CutPiece piece = addPiece(m, idx, c, realCutLen, pieceDesc, sx, sy, ex, ey, pieceAlt);
                strokeGenerated.add(piece);
                localWalls.add(new double[]{sx, sy, ex, ey, pieceHalf});
                totalPiecesAdded++;
                placedInStroke++;
            }

            if (placedInStroke > 0) {
                sumUniformGaps += uniformGap;
                gapSamples++;
                if (idx == activeIdxForGap) {
                    activeGap = uniformGap;
                    activePlaced = placedInStroke;
                }
            }
            frozenWalls.addAll(strokeGenerated);
        }

        m.maxAllowedCopiesForActiveStroke = activeMaxCopies;
        if (totalPiecesAdded > 0 && gapSamples > 0) {
            double avgGap = sumUniformGaps / gapSamples;
            // La luz que se muestra es la del grupo/espacio activo, no el promedio de todos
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
        double wallBlockRadius = 0.05; // el marco no bloquea; cada poste interior bloquea con su medio ancho (w[4])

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

    private static double[] computeExactConnectedNormalSpan(double seedX, double seedY,
                                                           double seedProj, double refAlong,
                                                           double hw, double hh,
                                                           double ux, double uy,
                                                           double nx, double ny,
                                                           List<double[]> walls, double halfBar) {
        CellRegion cell = buildConnectedCellRegion(seedX, seedY, hw, hh, walls, halfBar);
        return cell.projectBounds(nx, ny, halfBar);
    }

    private static double[] findBestAnchorAlongBar(double baseX, double baseY,
                                                   double ux, double uy,
                                                   double refX, double refY,
                                                   double hw, double hh,
                                                   List<double[]> walls, double pad) {
        return findConnectedPointAlongBar(baseX, baseY, ux, uy, refX, refY, hw, hh, walls, pad);
    }

    private static double[] computeBarIntervalAlongLine(double anchorX, double anchorY,
                                                        double ux, double uy,
                                                        double nx, double ny,
                                                        List<double[]> walls, double halfBar,
                                                        double hw, double hh) {
        double maxRay = Math.hypot(hw * 2.0, hh * 2.0);
        double[] leftRay = trimRayAgainstWalls(anchorX - nx * halfBar, anchorY - ny * halfBar, ux, uy, maxRay, walls);
        double[] centerRay = trimRayAgainstWalls(anchorX, anchorY, ux, uy, maxRay, walls);
        double[] rightRay = trimRayAgainstWalls(anchorX + nx * halfBar, anchorY + ny * halfBar, ux, uy, maxRay, walls);
        double posT = Math.min(leftRay[0], Math.min(centerRay[0], rightRay[0]));
        double negT = Math.min(leftRay[1], Math.min(centerRay[1], rightRay[1]));
        return new double[]{negT, posT, centerRay[3], centerRay[2]};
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

    /** Luz de borde a borde: afina los extremos de la celda hasta tocar la cara real del material. */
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
                                                double x1, double y1, double x2, double y2, boolean alt) {
        ProjectModel.CutPiece piece = newInterior(m, alt, len, desc, x1, y1, x2, y2);
        piece.sourceStrokeIndex = strokeIdx;
        piece.generatedMemberIndex = memberIdx;
        m.innerSegments.add(piece);

        ProjectModel.CutPiece listPiece = newInterior(m, alt, len, desc, x1, y1, x2, y2);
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

    /**
     * Piezas del marco rectangular con su contorno REAL: trapecios a 45 grados si el marco va a inglete,
     * o cabezales completos con laterales entre ellos si va a tope. Asi nunca quedan cuadrados ni encimados.
     */
    private static void addRectFrameSegments(ProjectModel m, double wOut, double hOut, double f,
                                             double cHw, double cHh, boolean door) {
        double hwIn = m.innerWidthCm / 2.0;
        double hhIn = m.innerHeightCm / 2.0;
        double hwOut = hwIn + f;
        double hhOut = hhIn + f;
        boolean square = !door && Math.abs(wOut - hOut) < 0.05;

        String descW;
        String descH;
        double lenW = wOut;
        double lenH = hOut;
        double[][] cBottom;
        double[][] cRight;
        double[][] cTop;
        double[][] cLeft;
        if (m.frameMitreCut) {
            descW = square ? "Ext. A/B: 45° tubo (45° tronz.)" : "Ext. A/B: 45° tubo (45° tronz.) [Ancho]";
            descH = square ? "Ext. A/B: 45° tubo (45° tronz.)" : "Ext. A/B: 45° tubo (45° tronz.) [Alto]";
            cBottom = new double[][]{{-hwOut, -hhOut}, {hwOut, -hhOut}, {hwIn, -hhIn}, {-hwIn, -hhIn}};
            cRight = new double[][]{{hwIn, -hhIn}, {hwOut, -hhOut}, {hwOut, hhOut}, {hwIn, hhIn}};
            cTop = new double[][]{{-hwIn, hhIn}, {hwIn, hhIn}, {hwOut, hhOut}, {-hwOut, hhOut}};
            cLeft = new double[][]{{-hwOut, -hhOut}, {-hwIn, -hhIn}, {-hwIn, hhIn}, {-hwOut, hhOut}};
            if (door) {
                descW = "Ext. A/B: 45° tubo (45° tronz.) [Superior]";
                descH = "Ext. Sup: 45° tubo (45° tronz.) | Ext. Inf: 90° tubo (0° tronz.) [Laterales]";
                lenH = hOut - f;
                cRight = new double[][]{{hwIn, -hhIn}, {hwOut, -hhIn}, {hwOut, hhOut}, {hwIn, hhIn}};
                cLeft = new double[][]{{-hwOut, -hhIn}, {-hwIn, -hhIn}, {-hwIn, hhIn}, {-hwOut, hhOut}};
            }
        } else {
            descW = door ? "Ext. A/B: 90° tubo (0° tronz.) [Cabezal]" : "Ext. A/B: 90° tubo (0° tronz.) [Cabezales]";
            descH = "Ext. A/B: 90° tubo (0° tronz.) [Laterales]";
            lenH = Math.max(1.0, hOut - 2.0 * f);
            cBottom = new double[][]{{-hwOut, -hhOut}, {hwOut, -hhOut}, {hwOut, -hhIn}, {-hwOut, -hhIn}};
            cRight = new double[][]{{hwIn, -hhIn}, {hwOut, -hhIn}, {hwOut, hhIn}, {hwIn, hhIn}};
            cTop = new double[][]{{-hwOut, hhIn}, {hwOut, hhIn}, {hwOut, hhOut}, {-hwOut, hhOut}};
            cLeft = new double[][]{{-hwOut, -hhIn}, {-hwIn, -hhIn}, {-hwIn, hhIn}, {-hwOut, hhIn}};
        }

        ProjectModel.CutPiece sBottom = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, lenW, descW, -cHw, -cHh, cHw, -cHh);
        ProjectModel.CutPiece sRight = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, lenH, descH, cHw, -cHh, cHw, cHh);
        ProjectModel.CutPiece sTop = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, lenW, descW, cHw, cHh, -cHw, cHh);
        ProjectModel.CutPiece sLeft = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, lenH, descH, -cHw, cHh, -cHw, -cHh);
        sBottom.contour2D = cBottom;
        sRight.contour2D = cRight;
        sTop.contour2D = cTop;
        sLeft.contour2D = cLeft;
        if (door) {
            // Sin pieza de abajo: los laterales bajan hasta el borde inferior del hueco (el piso).
            sRight.y1 = -hhIn;
            sLeft.y2 = -hhIn;
        } else {
            m.outerSegments.add(sBottom);
        }
        m.outerSegments.add(sRight);
        m.outerSegments.add(sTop);
        m.outerSegments.add(sLeft);
    }

    private static void buildRectangle(ProjectModel m, double wOut, double hOut, boolean door) {
        double hw = wOut / 2.0;
        double hh = hOut / 2.0;
        double f = m.frameFaceCm;

        double cHw = hw - f / 2.0;
        double cHh = hh - f / 2.0;
        addRectFrameSegments(m, wOut, hOut, f, cHw, cHh, door);

        if (door) {
            if (m.frameMitreCut) {
                m.cornerAngleSummary = "Puerta 3 lados | Esquinas superiores: 45° tubo (Tronzadora: 45°) | Base: 90° recto";
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, wOut,
                        "Ext. A/B: 45° tubo (45° tronz.) [Superior]", 0, 0, 0, 0));
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, hOut - f,
                        "Ext. Sup: 45° tubo (45° tronz.) | Ext. Inf: 90° tubo (0° tronz.) [Laterales]", 0, 0, 0, 0));
            } else {
                m.cornerAngleSummary = "Puerta 3 lados a tope | Tubo: 90° recto (Tronzadora: 0°)";
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, wOut,
                        "Ext. A/B: 90° tubo (0° tronz.) [Cabezal]", 0, 0, 0, 0));
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, Math.max(1.0, hOut - 2.0 * f),
                        "Ext. A/B: 90° tubo (0° tronz.) [Laterales]", 0, 0, 0, 0));
            }
        } else if (m.frameMitreCut) {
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
        boolean s2On = m.enableSecondDirection && m.secondCount > 0;

        if (m.infillType == ProjectModel.InfillType.CROSS_HV) {
            // Sentido 1 = verticales (piezas ENTERAS). Sentido 2 (si esta activo) = horizontales; si no, hay tantas
            // horizontales como verticales. Las horizontales se cortan en TRAMOS entre las verticales y el marco.
            int nV;
            int nH;
            if (m.enableSecondDirection) {
                nV = clampCount(m, false, count, inW, fitWidth(m, barW));
                nH = clampCount(m, true, Math.max(0, m.secondCount), inH, fitWidth(m, barW));
            } else {
                nV = clampCount(m, false, count, Math.min(inW, inH), fitWidth(m, barW));
                nH = nV;
            }
            if (nV == 1 && nH == 1) {
                ProjectModel.CutPiece vert = new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, inH,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, -inH / 2.0, 0, inH / 2.0);
                m.innerSegments.add(vert);
                m.cutList.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, inH,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, 0, 0, 0));
                List<ProjectModel.CutPiece> full = new ArrayList<>();
                full.add(vert);
                addSplitPieces(m, -inW / 2.0, 0, inW / 2.0, 0, full, barW / 2.0, 90.0, "Cruz Hor.");
                m.spacingAdvisory = "Cruz (+): 1 vertical entera y 1 horizontal en 2 tramos, con cortes a 90° (0° tronzadora).";
                return;
            }
            int s0 = m.innerSegments.size();
            double gapV = nV > 0 ? addRectBars(m, true, nV, inW, inH, barW,
                    "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]") : -1.0;
            List<ProjectModel.CutPiece> fullV = new ArrayList<>(m.innerSegments.subList(s0, m.innerSegments.size()));
            double gapH = nH > 0 ? addRectBarsSplit(m, false, nH, inW, inH, barW,
                    "Cruz Hor.", fullV) : -1.0;
            applyGridSpacing(m, nV, nH, gapV, gapH, barW);
            return;
        }

        if (m.infillType == ProjectModel.InfillType.CROSS_X) {
            int nD1 = Math.max(1, count);
            int nD2 = m.enableSecondDirection ? Math.max(0, m.secondCount) : nD1;
            if (nD1 > 1 || nD2 != 1) {
                double perpSpan = 2.0 * inW * inH / Math.hypot(inW, inH);
                nD1 = clampCountC(m, false, nD1, perpSpan, fitWidth(m, barW));
                if (m.enableSecondDirection) nD2 = clampCountC(m, true, nD2, perpSpan, fitWidth(m, barW));
                else nD2 = nD1;
            }
            if (nD1 != 1 || nD2 != 1) {
                addObliqueFamilies(m, inW, inH, barW, nD1, nD2);
                return;
            }
            double diag = Math.hypot(inW, inH);
            double angDeg = Math.toDegrees(Math.atan2(inH, inW));
            double cutEnd = 90.0 - angDeg / 2.0;
            double sawEnd = 90.0 - cutEnd;
            String desc = String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.) [Diagonal X]", cutEnd, sawEnd);
            // Una diagonal ENTERA y la otra en 2 tramos que llegan a sus caras.
            ProjectModel.CutPiece d1 = new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, diag, desc,
                    -inW / 2.0, -inH / 2.0, inW / 2.0, inH / 2.0);
            m.innerSegments.add(d1);
            m.cutList.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, diag, desc, 0, 0, 0, 0));
            List<ProjectModel.CutPiece> full = new ArrayList<>();
            full.add(d1);
            addSplitPieces(m, -inW / 2.0, inH / 2.0, inW / 2.0, -inH / 2.0, full, barW / 2.0, cutEnd, "Diagonal X");
            m.spacingAdvisory = "Equis (X): 1 diagonal entera y la otra en 2 tramos de esquina interior al centro.";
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
            rays = Math.min(40, rays + ((m.enableSecondDirection && m.secondCount > 0) ? m.secondCount : 0));
            if (rays > targets.length) targets = evenBoxTargets(rays, inW, inH);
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

        boolean s2Capable = m.infillType == ProjectModel.InfillType.VERTICAL
                || m.infillType == ProjectModel.InfillType.HORIZONTAL
                || m.infillType == ProjectModel.InfillType.DIAGONAL;
        if (count == 0 && !(s2On && s2Capable)) return;

        if (m.infillType == ProjectModel.InfillType.VERTICAL) {
            // Sentido 1 = verticales ENTERAS. Sentido 2 = horizontales en TRAMOS entre las verticales.
            count = clampCount(m, false, count, inW, fitWidth(m, barW));
            List<ProjectModel.CutPiece> full = new ArrayList<>();
            if (count > 0) {
                boolean[] altV = templatePlan(m, count);
                double[] wV = widthsOf(m, altV);
                double[] gapBox = new double[1];
                double[] centersV = uniformCenters(-inW / 2.0, inW, wV, gapBox);
                double gap = gapBox[0];
                m.clearSpacingCm = gap;
                m.centerToCenterSpacingCm = gap + barW;
                updateSpacingAdvisory(m, gap, inW, barW);

                int s0 = m.innerSegments.size();
                for (int i = 0; i < count; i++) {
                    double cx = centersV[i];
                    m.innerSegments.add(newInterior(m, altV[i], inH,
                            "Arr/Abj: 90° tubo (0° tronz.) [Vertical]",
                            cx, -inH / 2.0, cx, inH / 2.0
                    ));
                }
                addListRows(m, altV, inH, "Arr/Abj: 90° tubo (0° tronz.) [Verticales]");
                full.addAll(m.innerSegments.subList(s0, m.innerSegments.size()));
            }
            if (s2On) {
                int c2 = clampCount(m, true, m.secondCount, inH, fitWidth(m, barW));
                if (c2 > 0) {
                    m.clearSpacingSecondCm = addRectBarsSplit(m, false, c2, inW, inH, barW, "Horizontal", full);
                    appendSecondAdvisory(m);
                }
            }
        } else if (m.infillType == ProjectModel.InfillType.HORIZONTAL) {
            // Sentido 1 = horizontales ENTERAS. Sentido 2 = verticales en TRAMOS entre las horizontales.
            count = clampCount(m, false, count, inH, fitWidth(m, barW));
            List<ProjectModel.CutPiece> full = new ArrayList<>();
            if (count > 0) {
                boolean[] altH = templatePlan(m, count);
                double[] wH = widthsOf(m, altH);
                double[] gapBox = new double[1];
                double[] centersH = uniformCenters(-inH / 2.0, inH, wH, gapBox);
                double gap = gapBox[0];
                m.clearSpacingCm = gap;
                m.centerToCenterSpacingCm = gap + barW;
                updateSpacingAdvisory(m, gap, inH, barW);

                int s0 = m.innerSegments.size();
                for (int i = 0; i < count; i++) {
                    double cy = centersH[i];
                    m.innerSegments.add(newInterior(m, altH[i], inW,
                            "Izq/Der: 90° tubo (0° tronz.) [Horizontal]",
                            -inW / 2.0, cy, inW / 2.0, cy
                    ));
                }
                addListRows(m, altH, inW, "Izq/Der: 90° tubo (0° tronz.) [Horizontales]");
                full.addAll(m.innerSegments.subList(s0, m.innerSegments.size()));
            }
            if (s2On) {
                int c2 = clampCount(m, true, m.secondCount, inW, fitWidth(m, barW));
                if (c2 > 0) {
                    m.clearSpacingSecondCm = addRectBarsSplit(m, true, c2, inW, inH, barW, "Vertical", full);
                    appendSecondAdvisory(m);
                }
            }
        } else if (m.infillType == ProjectModel.InfillType.DIAGONAL) {
            double diagSpan = (inW + inH) / Math.sqrt(2.0);
            count = clampCountC(m, false, count, diagSpan, fitWidth(m, barW));
            int s0 = m.innerSegments.size();
            if (count > 0) addDiagonalDirection(m, inW, inH, barW, count, true, "Diag. /", null);
            List<ProjectModel.CutPiece> full = new ArrayList<>(m.innerSegments.subList(s0, m.innerSegments.size()));
            if (s2On) {
                int c2 = clampCountC(m, true, m.secondCount, diagSpan, fitWidth(m, barW));
                if (c2 > 0) addDiagonalDirection(m, inW, inH, barW, c2, false, "Diag. \\", full);
            }
        }
    }

    // ------------------------------------------------------------------
    // Limites de cantidad (que los barrotes no se encimen ni "engorden") y barrotes partidos en tramos
    // ------------------------------------------------------------------

    // ------------------------------------------------------------------
    // Equis / Pizza con mas piezas por sentido
    // ------------------------------------------------------------------

    private static double wallAngleAt(double px, double py, double ux, double uy, double hw, double hh) {
        boolean onV = Math.abs(Math.abs(px) - hw) < 0.05;
        boolean onH = Math.abs(Math.abs(py) - hh) < 0.05;
        double c = (onV && !onH) ? Math.abs(uy) : Math.abs(ux);
        return Math.toDegrees(Math.acos(Math.min(1.0, c)));
    }

    private static String wholeDesc(double angA, double angB, String tag) {
        if (Math.abs(angA - angB) < 0.05) {
            return String.format(Locale.US, "Ext. A/B: %s° tubo (%s° tronz.) [%s]",
                    angTxt(angA), angTxt(Math.abs(90.0 - angA)), tag);
        }
        return String.format(Locale.US, "Ext. A: %s° tubo (%s° tronz.) | Ext. B: %s° tubo (%s° tronz.) [%s]",
                angTxt(angA), angTxt(Math.abs(90.0 - angA)), angTxt(angB), angTxt(Math.abs(90.0 - angB)), tag);
    }

    /** Equis con varias piezas: paralelas a cada diagonal del marco. Sentido 1 = enteras, Sentido 2 = en tramos. */
    private static void addObliqueFamilies(ProjectModel m, double inW, double inH, double barW, int n1, int n2) {
        double hw = inW / 2.0;
        double hh = inH / 2.0;
        double diag = Math.hypot(inW, inH);
        double k = inW * inH / diag;
        List<ProjectModel.CutPiece> full = new ArrayList<>();
        for (int fam = 0; fam < 2; fam++) {
            int n = (fam == 0) ? n1 : n2;
            double dxu = inW / diag;
            double dyu = (fam == 0 ? inH : -inH) / diag;
            for (int i = 1; i <= n; i++) {
                double o = -k + i * (2.0 * k) / (n + 1);
                double px = -dyu * o;
                double py = dxu * o;
                double[] seg = clipSegmentToBox(px - dxu * diag, py - dyu * diag, px + dxu * diag, py + dyu * diag,
                        -hw, hw, -hh, hh);
                if (seg == null) continue;
                double len = Math.hypot(seg[2] - seg[0], seg[3] - seg[1]);
                if (len < 1.0) continue;
                double ux = (seg[2] - seg[0]) / len;
                double uy = (seg[3] - seg[1]) / len;
                double aA = wallAngleAt(seg[0], seg[1], ux, uy, hw, hh);
                double aB = wallAngleAt(seg[2], seg[3], ux, uy, hw, hh);
                if (fam == 0) {
                    String desc = wholeDesc(aA, aB, "Diagonal X");
                    ProjectModel.CutPiece p = newInterior(m, false, len, desc, seg[0], seg[1], seg[2], seg[3]);
                    m.innerSegments.add(p);
                    addListRow(m, false, 1, len, desc);
                    full.add(p);
                } else {
                    addSplitPieces(m, seg[0], seg[1], seg[2], seg[3], full, barW / 2.0, aA, aB, "Diagonal X", false);
                }
            }
        }
        double step1 = 2.0 * k / (n1 + 1);
        m.clearSpacingCm = Math.max(0.0, step1 - barW);
        m.centerToCenterSpacingCm = step1;
        if (n2 > 0) m.clearSpacingSecondCm = Math.max(0.0, 2.0 * k / (n2 + 1) - barW);
        m.spacingAdvisory = String.format(Locale.US,
                "Equis (X): %d diagonal(es) entera(s) y %d en tramos. Luz libre: %s.",
                n1, n2, LocalizationHelper.formatShortLength(m.clearSpacingCm, m.unitSystem));
    }

    /** Puntas de los rayos de la Pizza (rectangulo) repartidas parejo por angulo. */
    private static double[][] evenBoxTargets(int n, double inW, double inH) {
        double hw = inW / 2.0;
        double hh = inH / 2.0;
        double[][] t = new double[n][2];
        for (int i = 0; i < n; i++) {
            double a = 2.0 * Math.PI * i / n;
            double c = Math.cos(a);
            double s = Math.sin(a);
            double tx = Math.abs(c) < 1e-9 ? Double.MAX_VALUE : hw / Math.abs(c);
            double ty = Math.abs(s) < 1e-9 ? Double.MAX_VALUE : hh / Math.abs(s);
            double r = Math.min(tx, ty);
            t[i][0] = c * r;
            t[i][1] = s * r;
        }
        return t;
    }

    // ------------------------------------------------------------------
    // Soleras sobre postes cortos, con espejo en el grupo opuesto
    // ------------------------------------------------------------------

    /** true si la pieza es un poste corto (todos en modo corto; los pares en modo corto intercalado). */
    static boolean isShortPiece(ProjectModel m, ProjectModel.CutPiece p) {
        if (p == null || p.solera || p.sourceStrokeIndex < 0 || p.sourceStrokeIndex >= m.customStrokes.size()) {
            return false;
        }
        ProjectModel.CustomStroke st = m.customStrokes.get(p.sourceStrokeIndex);
        if (st.postMode == 0) return false;
        return st.postMode == 1 || (p.generatedMemberIndex % 2 == 0);
    }

    private static List<ProjectModel.CutPiece> piecesOfStroke(ProjectModel m, int strokeIdx) {
        List<ProjectModel.CutPiece> out = new ArrayList<>();
        for (ProjectModel.CutPiece p : m.innerSegments) {
            if (!p.solera && p.sourceStrokeIndex == strokeIdx) out.add(p);
        }
        return out;
    }

    private static boolean isVerticalPost(ProjectModel.CutPiece p) {
        return Math.abs(p.y2 - p.y1) >= Math.abs(p.x2 - p.x1);
    }

    /** {minLateral, maxLateral, mediaPerp, perpBajo, perpAlto, cantidad}; null si no hay postes cortos. */
    private static double[] groupStats(ProjectModel m, List<ProjectModel.CutPiece> ps, boolean horizontal) {
        double lo = Double.MAX_VALUE;
        double hi = -Double.MAX_VALUE;
        double perpSum = 0.0;
        int n = 0;
        int shorts = 0;
        for (ProjectModel.CutPiece p : ps) {
            double half = m.faceOf(p) / 2.0;
            double a = horizontal ? p.x1 : p.y1;
            double b = horizontal ? p.x2 : p.y2;
            lo = Math.min(lo, Math.min(a, b) - half);
            hi = Math.max(hi, Math.max(a, b) + half);
            n++;
            if (isShortPiece(m, p)) {
                perpSum += horizontal ? 0.5 * (p.y1 + p.y2) : 0.5 * (p.x1 + p.x2);
                shorts++;
            }
        }
        if (n == 0 || shorts == 0) return null;
        double mean = perpSum / shorts;
        double sgn = mean >= 0.0 ? 1.0 : -1.0;
        double qLow = -Double.MAX_VALUE;
        double qHigh = Double.MAX_VALUE;
        double aLow = Double.MAX_VALUE;
        double aHigh = -Double.MAX_VALUE;
        for (ProjectModel.CutPiece p : ps) {
            if (!isShortPiece(m, p)) continue;
            double pa = sgn * (horizontal ? p.y1 : p.x1);
            double pb = sgn * (horizontal ? p.y2 : p.x2);
            qLow = Math.max(qLow, Math.min(pa, pb));
            qHigh = Math.min(qHigh, Math.max(pa, pb));
            aLow = Math.min(aLow, Math.min(pa, pb));
            aHigh = Math.max(aHigh, Math.max(pa, pb));
        }
        if (qLow > qHigh) {
            qLow = aLow;
            qHigh = aHigh;
        }
        return new double[]{lo, hi, mean, qLow, qHigh, n};
    }

    private static int findMirrorStroke(ProjectModel m, int base, boolean horizontal, double[] st) {
        for (int si = 0; si < m.customStrokes.size(); si++) {
            if (si == base) continue;
            List<ProjectModel.CutPiece> g2 = piecesOfStroke(m, si);
            double[] s2 = groupStats(m, g2, horizontal);
            if (s2 == null) continue;
            boolean oriented = true;
            for (ProjectModel.CutPiece p : g2) {
                if (isShortPiece(m, p) && isVerticalPost(p) != horizontal) oriented = false;
            }
            if (!oriented) continue;
            if ((int) s2[5] != (int) st[5]) continue;
            if (st[2] * s2[2] >= 0.0) continue;
            if (Math.abs(s2[0] - st[0]) > 1.0 || Math.abs(s2[1] - st[1]) > 1.0) continue;
            if (Math.abs((s2[4] - s2[3]) - (st[4] - st[3])) > 1.0) continue;
            if (Math.abs(Math.abs(s2[2]) - Math.abs(st[2])) > 1.5) continue;
            return si;
        }
        return -1;
    }

    /**
     * Crea una solera a partir del trazo dibujado (x0,y0)-(x1,y1): detecta el grupo de postes cortos que cruza
     * y si hay un grupo identico en el extremo opuesto (espejo). null si el trazo no cruza postes cortos.
     */
    public static ProjectModel.SoleraSpec createSolera(ProjectModel m, double x0, double y0, double x1, double y1) {
        if (m == null) return null;
        boolean horizontal = Math.abs(x1 - x0) >= Math.abs(y1 - y0);
        double lo = horizontal ? Math.min(x0, x1) : Math.min(y0, y1);
        double hi = horizontal ? Math.max(x0, x1) : Math.max(y0, y1);
        double perp = horizontal ? 0.5 * (y0 + y1) : 0.5 * (x0 + x1);
        int bestStroke = -1;
        int bestHits = 0;
        for (int si = 0; si < m.customStrokes.size(); si++) {
            int hits = 0;
            for (ProjectModel.CutPiece p : piecesOfStroke(m, si)) {
                if (!isShortPiece(m, p)) continue;
                if (Math.hypot(p.x2 - p.x1, p.y2 - p.y1) < 0.1) continue;
                if (isVerticalPost(p) != horizontal) continue;
                double lat = horizontal ? 0.5 * (p.x1 + p.x2) : 0.5 * (p.y1 + p.y2);
                double pa = horizontal ? p.y1 : p.x1;
                double pb = horizontal ? p.y2 : p.x2;
                if (perp < Math.min(pa, pb) - 1.0 || perp > Math.max(pa, pb) + 1.0) continue;
                if (lat < lo - 2.0 || lat > hi + 2.0) continue;
                hits++;
            }
            if (hits > bestHits) {
                bestHits = hits;
                bestStroke = si;
            }
        }
        if (bestStroke < 0) return null;
        double[] st = groupStats(m, piecesOfStroke(m, bestStroke), horizontal);
        if (st == null) return null;
        ProjectModel.SoleraSpec s = new ProjectModel.SoleraSpec();
        s.horizontal = horizontal;
        s.side = st[2] >= 0.0 ? 1 : -1;
        s.groupStroke = bestStroke;
        double hh = (horizontal ? m.innerHeightCm : m.innerWidthCm) / 2.0;
        s.distCm = Math.max(0.0, hh - Math.abs(perp) - Math.max(0.3, m.soleraFaceCm) / 2.0);
        s.mirrorStroke = findMirrorStroke(m, bestStroke, horizontal, st);
        return s;
    }

    private static void appendSoleras(ProjectModel m) {
        if (m.soleras.isEmpty()) return;
        double face = Math.max(0.3, m.soleraFaceCm);
        for (ProjectModel.SoleraSpec s : m.soleras) {
            if (s.groupStroke < 0 || s.groupStroke >= m.customStrokes.size()) continue;
            double[] st = groupStats(m, piecesOfStroke(m, s.groupStroke), s.horizontal);
            if (st == null) continue;
            double hh = (s.horizontal ? m.innerHeightCm : m.innerWidthCm) / 2.0;
            double minDist = Math.max(0.0, hh - st[4]);
            double maxDist = Math.max(minDist, Math.min(hh - face - 0.5, hh - st[3] - face));
            s.minDistCm = minDist;
            s.maxDistCm = maxDist;
            s.distCm = Math.max(minDist, Math.min(maxDist, s.distCm));
            double center = hh - s.distCm - face / 2.0;
            placeSolera(m, s.horizontal, st, face, s.side * center);
            if (s.mirrorStroke >= 0 && s.mirrorStroke < m.customStrokes.size()) {
                double[] st2 = groupStats(m, piecesOfStroke(m, s.mirrorStroke), s.horizontal);
                if (st2 != null) placeSolera(m, s.horizontal, st2, face, -s.side * center);
            }
        }
    }

    private static void placeSolera(ProjectModel m, boolean horizontal, double[] st, double face, double center) {
        double len = st[1] - st[0];
        if (len < 1.0) return;
        double x1;
        double y1;
        double x2;
        double y2;
        if (horizontal) {
            x1 = st[0];
            x2 = st[1];
            y1 = center;
            y2 = center;
        } else {
            y1 = st[0];
            y2 = st[1];
            x1 = center;
            x2 = center;
        }
        String desc = "Ext. A/B: 90° tubo (0° tronz.) [Solera]";
        for (int k = 0; k < 2; k++) {
            ProjectModel.CutPiece p = newInterior(m, false, len, desc, x1, y1, x2, y2);
            p.solera = true;
            p.profileName = m.soleraProfileName;
            p.widthCm = face;
            p.depthCm = Math.max(0.1, m.soleraDepthCm);
            if (k == 0) m.innerSegments.add(p);
            else m.cutList.add(p);
        }
    }

    /** Cuantos barrotes caben en 'span' repartidos con luz libre >= 1 cm contra caras (luz a ambos lados). */
    private static int maxFitEdge(double span, double barW) {
        return Math.max(0, (int) Math.floor((span - MIN_CLEAR_GAP_CM) / (barW + MIN_CLEAR_GAP_CM)));
    }

    /** Igual, pero cuando el reparto es parejo centro a centro (diagonales y poligonos). */
    private static int maxFitCenter(double span, double barW) {
        return Math.max(0, (int) Math.floor((span - barW - MIN_CLEAR_GAP_CM) / (barW + MIN_CLEAR_GAP_CM)));
    }

    private static int clampCount(ProjectModel m, boolean second, int requested, double span, double barW) {
        return applyClamp(m, second, requested, maxFitEdge(span, barW));
    }

    private static int clampCountC(ProjectModel m, boolean second, int requested, double span, double barW) {
        return applyClamp(m, second, requested, maxFitCenter(span, barW));
    }

    private static int applyClamp(ProjectModel m, boolean second, int requested, int max) {
        if (requested <= max) return requested;
        m.countsClamped = true;
        if (second) m.secondCount = max;
        else m.infillCount = max;
        return max;
    }

    /** Alto del poligono (en la direccion perpendicular a las barras) al girarlo rotDeg grados. */
    private static double polyExtent(double[][] verts, double rotDeg) {
        double rad = Math.toRadians(rotDeg);
        double cosR = Math.cos(rad);
        double sinR = Math.sin(rad);
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (double[] v : verts) {
            double ry = -v[0] * sinR + v[1] * cosR;
            if (ry < minY) minY = ry;
            if (ry > maxY) maxY = ry;
        }
        return maxY - minY;
    }

    private static String angTxt(double a) {
        return (Math.abs(a - Math.rint(a)) < 0.05)
                ? String.format(Locale.US, "%d", (long) Math.rint(a))
                : String.format(Locale.US, "%.1f", a);
    }

    /**
     * Pone una barra de (x1,y1) a (x2,y2) pero CORTADA en tramos: cada vez que cruza una de las piezas enteras
     * ('against') se parte en la cara de esa pieza. Asi solo un grupo lleva piezas completas y el otro grupo son
     * tramos menores entre barrotes / marco. Cada tramo queda como pieza aparte (numeracion y lista de cortes).
     */
    private static void addSplitPieces(ProjectModel m, double x1, double y1, double x2, double y2,
                                       List<ProjectModel.CutPiece> against, double halfBar,
                                       double frameCutDeg, String tag) {
        addSplitPieces(m, x1, y1, x2, y2, against, halfBar, frameCutDeg, tag, false);
    }

    private static void addSplitPieces(ProjectModel m, double x1, double y1, double x2, double y2,
                                       List<ProjectModel.CutPiece> against, double halfBar,
                                       double frameCutDeg, String tag, boolean alt) {
        addSplitPieces(m, x1, y1, x2, y2, against, halfBar, frameCutDeg, frameCutDeg, tag, alt);
    }

    private static void addSplitPieces(ProjectModel m, double x1, double y1, double x2, double y2,
                                       List<ProjectModel.CutPiece> against, double halfBar,
                                       double frameCutDegA, double frameCutDegB, String tag, boolean alt) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        if (len < 1.0) return;
        double ux = dx / len;
        double uy = dy / len;

        List<double[]> cuts = new ArrayList<>();
        if (against != null) {
            for (ProjectModel.CutPiece q : against) {
                double qdx = q.x2 - q.x1;
                double qdy = q.y2 - q.y1;
                double ql = Math.hypot(qdx, qdy);
                if (ql < 0.1) continue;
                double qux = qdx / ql;
                double quy = qdy / ql;
                double qnx = -quy;
                double qny = qux;
                double denom = qnx * ux + qny * uy;
                if (Math.abs(denom) < 0.05) continue;
                double tc = (qnx * (q.x1 - x1) + qny * (q.y1 - y1)) / denom;
                double hx = x1 + ux * tc;
                double hy = y1 + uy * tc;
                double sQ = (hx - q.x1) * qux + (hy - q.y1) * quy;
                double hq = (m.faceOf(q) > 0.0) ? m.faceOf(q) / 2.0 : halfBar;
                if (sQ < -hq - 0.5 || sQ > ql + hq + 0.5) continue;
                double w = hq / Math.abs(denom);
                double ang = Math.toDegrees(Math.acos(Math.min(1.0, Math.abs(qux * ux + quy * uy))));
                cuts.add(new double[]{tc - w, tc + w, ang});
            }
        }
        Collections.sort(cuts, (a, b) -> Double.compare(a[0], b[0]));

        int lid = 100000 + m.innerSegments.size();
        double cursor = 0.0;
        double startAng = frameCutDegA;
        for (double[] c : cuts) {
            if (c[1] <= cursor) continue;
            if (c[0] > cursor + 0.5) {
                emitSplit(m, x1, y1, ux, uy, cursor, c[0], startAng, c[2], tag, lid, alt);
            }
            cursor = c[1];
            startAng = c[2];
        }
        if (len - cursor > 0.5) {
            emitSplit(m, x1, y1, ux, uy, cursor, len, startAng, frameCutDegB, tag, lid, alt);
        }
    }

    private static void emitSplit(ProjectModel m, double x1, double y1, double ux, double uy,
                                  double a, double b, double angA, double angB, String tag, int lid, boolean alt) {
        double sx = x1 + ux * a;
        double sy = y1 + uy * a;
        double ex = x1 + ux * b;
        double ey = y1 + uy * b;
        double len = b - a;
        String desc;
        if (Math.abs(angA - angB) < 0.05) {
            desc = String.format(Locale.US, "Ext. A/B: %s° tubo (%s° tronz.) [%s]",
                    angTxt(angA), angTxt(Math.abs(90.0 - angA)), tag);
        } else {
            desc = String.format(Locale.US, "Ext. A: %s° tubo (%s° tronz.) | Ext. B: %s° tubo (%s° tronz.) [%s]",
                    angTxt(angA), angTxt(Math.abs(90.0 - angA)),
                    angTxt(angB), angTxt(Math.abs(90.0 - angB)), tag);
        }
        ProjectModel.CutPiece piece = newInterior(m, alt, len, desc, sx, sy, ex, ey);
        piece.lineId = lid;
        m.innerSegments.add(piece);
        addListRow(m, alt, 1, len, desc);
    }

    /** Igual que addRectBars (misma luz libre) pero cada barra va en tramos entre las piezas enteras 'against'. */
    private static double addRectBarsSplit(ProjectModel m, boolean vertical, int count, double inW, double inH,
                                           double barW, String tag, List<ProjectModel.CutPiece> against) {
        double span = vertical ? inW : inH;
        boolean[] altS = templatePlan(m, count);
        double[] gapBox = new double[1];
        double[] centersS = uniformCenters(-span / 2.0, span, widthsOf(m, altS), gapBox);
        for (int i = 0; i < count; i++) {
            double c = centersS[i];
            if (vertical) {
                addSplitPieces(m, c, -inH / 2.0, c, inH / 2.0, against, barW / 2.0, 90.0, tag, altS[i]);
            } else {
                addSplitPieces(m, -inW / 2.0, c, inW / 2.0, c, against, barW / 2.0, 90.0, tag, altS[i]);
            }
        }
        return gapBox[0];
    }

    /**
     * Barrotes paralelos repartidos con la misma luz libre entre si y contra el marco (misma formula
     * que Verticales / Horizontales). Devuelve la luz libre. vertical=true: barras verticales.
     */
    private static double addRectBars(ProjectModel m, boolean vertical, int count, double inW, double inH,
                                      double barW, String desc) {
        double span = vertical ? inW : inH;
        double len = vertical ? inH : inW;
        boolean[] altB = templatePlan(m, count);
        double[] gapBox = new double[1];
        double[] centersB = uniformCenters(-span / 2.0, span, widthsOf(m, altB), gapBox);
        for (int i = 0; i < count; i++) {
            double c = centersB[i];
            if (vertical) {
                m.innerSegments.add(newInterior(m, altB[i], len, desc, c, -inH / 2.0, c, inH / 2.0));
            } else {
                m.innerSegments.add(newInterior(m, altB[i], len, desc, -inW / 2.0, c, inW / 2.0, c));
            }
        }
        addListRows(m, altB, len, desc);
        return gapBox[0];
    }

    private static void applyGridSpacing(ProjectModel m, int nV, int nH, double gapV, double gapH, double barW) {
        if (nV > 0 && nH > 0) {
            m.clearSpacingCm = gapV;
            m.centerToCenterSpacingCm = gapV + barW;
            m.clearSpacingSecondCm = gapH;
            m.spacingAdvisory = String.format(Locale.US,
                    "Cruz: %d vertical(es) y %d horizontal(es). Luz libre vert.: %s | hor.: %s.",
                    nV, nH,
                    LocalizationHelper.formatShortLength(gapV, m.unitSystem),
                    LocalizationHelper.formatShortLength(gapH, m.unitSystem));
        } else if (nV > 0) {
            m.clearSpacingCm = gapV;
            m.centerToCenterSpacingCm = gapV + barW;
            updateSpacingAdvisory(m, gapV, gapV * (nV + 1) + nV * barW, barW);
        } else if (nH > 0) {
            m.clearSpacingCm = gapH;
            m.centerToCenterSpacingCm = gapH + barW;
            updateSpacingAdvisory(m, gapH, gapH * (nH + 1) + nH * barW, barW);
        } else {
            m.spacingAdvisory = "Agrega barrotes a la cruz con Sentido 1 / Sentido 2.";
        }
    }

    private static void appendSecondAdvisory(ProjectModel m) {
        m.spacingAdvisory = m.spacingAdvisory + String.format(Locale.US, " | Sentido 2: luz libre %s.",
                LocalizationHelper.formatShortLength(m.clearSpacingSecondCm, m.unitSystem));
    }

    private static void addDiagonalDirection(ProjectModel m, double inW, double inH, double barW,
                                             int count, boolean positiveSlope, String tag,
                                             List<ProjectModel.CutPiece> against) {
        double diagSpan = (inW + inH) / Math.sqrt(2.0);
        double step = diagSpan / (count + 1);
        boolean[] altD = templatePlan(m, count);
        boolean mixed = anyAlt(altD);
        double[] centersD = null;
        if (mixed) {
            // Plantilla A / B: luz libre pareja entre piezas de distinto ancho.
            double[] gapBox = new double[1];
            centersD = uniformCenters(0.0, diagSpan, widthsOf(m, altD), gapBox);
            m.clearSpacingCm = Math.max(0.0, gapBox[0]);
            m.centerToCenterSpacingCm = m.clearSpacingCm + barW;
        } else {
            m.clearSpacingCm = Math.max(0.0, step - barW);
            m.centerToCenterSpacingCm = step;
        }
        updateSpacingAdvisory(m, m.clearSpacingCm, diagSpan, barW);

        double cMin = positiveSlope ? ((-inW / 2.0) + (-inH / 2.0)) : ((-inW / 2.0) - (inH / 2.0));
        double cMax = positiveSlope ? ((inW / 2.0) + (inH / 2.0)) : ((inW / 2.0) - (-inH / 2.0));
        double cStep = (cMax - cMin) / (count + 1);

        for (int i = 1; i <= count; i++) {
            double c = mixed ? (cMin + centersD[i - 1] * Math.sqrt(2.0)) : (cMin + i * cStep);
            boolean altPiece = altD[i - 1];
            double[] seg = positiveSlope
                    ? clipLineXPlusYEqualsC(c, -inW / 2.0, inW / 2.0, -inH / 2.0, inH / 2.0)
                    : clipLineXMinusYEqualsC(c, -inW / 2.0, inW / 2.0, -inH / 2.0, inH / 2.0);
            if (seg != null) {
                double len = Math.hypot(seg[2] - seg[0], seg[3] - seg[1]);
                if (len > 1.0 && against != null) {
                    // Sentido 2: la diagonal va en tramos entre las diagonales enteras del Sentido 1.
                    addSplitPieces(m, seg[0], seg[1], seg[2], seg[3], against, barW / 2.0, 45.0, tag, altPiece);
                } else if (len > 1.0) {
                    String desc = "Ext. A/B: 45° tubo (45° tronz.) [" + tag + "]";
                    m.innerSegments.add(newInterior(m, altPiece, len, desc, seg[0], seg[1], seg[2], seg[3]));
                    addListRow(m, altPiece, 1, len, desc);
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
        final boolean circle = (m.shape == ProjectModel.ShapeType.CIRCLE);

        m.cornerAngleSummary = String.format(Locale.US,
                "Esquina %.1f° | Tubo: %.1f° (Tronzadora: %.1f°)",
                interiorAngle, cutAngleFromPipe, sawAngle);
        if (circle) {
            // Aro: una sola pieza curvada. Los barrotes llegan al aro con corte recto (ajustar a la curva).
            cutAngleFromPipe = 90.0;
            sawAngle = 0.0;
            m.cornerAngleSummary = String.format(Locale.US,
                    "Marco circular | Ø ext. %s | Ø eje del tubo %s",
                    LocalizationHelper.formatShortLength(spanOut, m.unitSystem),
                    LocalizationHelper.formatShortLength(Math.max(1.0, spanOut - f), m.unitSystem));
        }

        double startAngle = (n == 6) ? 0.0 : (Math.PI / n);
        double[][] verts = new double[n][2];
        for (int i = 0; i < n; i++) {
            double ang = startAngle + i * (2.0 * Math.PI / n);
            verts[i][0] = radiusCenter * Math.cos(ang);
            verts[i][1] = radiusCenter * Math.sin(ang);
        }
        double apothemInFrame = Math.max(2.0, apothemOut - f);
        double radiusInFrame = apothemInFrame / Math.cos(Math.PI / n);
        String polyDesc = circle ? "Aro curvado (rolar)"
                : String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.)", cutAngleFromPipe, sawAngle);
        for (int i = 0; i < n; i++) {
            int next = (i + 1) % n;
            ProjectModel.CutPiece seg = new ProjectModel.CutPiece(
                    "Marco", m.frameProfileName, 1, circle ? 0.0 : sideOut, polyDesc,
                    verts[i][0], verts[i][1], verts[next][0], verts[next][1]
            );
            double a0 = startAngle + i * (2.0 * Math.PI / n);
            double a1 = startAngle + next * (2.0 * Math.PI / n);
            seg.contour2D = new double[][]{
                    {radiusOut * Math.cos(a0), radiusOut * Math.sin(a0)},
                    {radiusOut * Math.cos(a1), radiusOut * Math.sin(a1)},
                    {radiusInFrame * Math.cos(a1), radiusInFrame * Math.sin(a1)},
                    {radiusInFrame * Math.cos(a0), radiusInFrame * Math.sin(a0)}
            };
            m.outerSegments.add(seg);
        }

        if (circle) {
            // Largo del aro medido por el eje del tubo: pi x (Ø exterior - ancho del tubo).
            double ringLen = Math.PI * Math.max(1.0, spanOut - f);
            m.cutList.add(new ProjectModel.CutPiece(
                    "Marco", m.frameProfileName, 1, ringLen,
                    String.format(Locale.US,
                            "Aro curvado (rolar) Ø ext. %s | Ø int. %s | Ø del eje (rolado) %s | Radio de rolado %s | Corte recto 90° y soldar a tope",
                            LocalizationHelper.formatShortLength(spanOut, m.unitSystem),
                            LocalizationHelper.formatShortLength(Math.max(1.0, spanOut - 2.0 * f), m.unitSystem),
                            LocalizationHelper.formatShortLength(Math.max(1.0, spanOut - f), m.unitSystem),
                            LocalizationHelper.formatShortLength(Math.max(0.5, (spanOut - f) / 2.0), m.unitSystem)),
                    0, 0, 0, 0
            ));
        } else {
            m.cutList.add(new ProjectModel.CutPiece(
                    "Marco", m.frameProfileName, n, sideOut,
                    String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.)", cutAngleFromPipe, sawAngle),
                    0, 0, 0, 0
            ));
        }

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
            int nV;
            int nH;
            double extV = polyExtent(inVerts, 90.0);
            double extH = polyExtent(inVerts, 0.0);
            if (m.enableSecondDirection) {
                nV = clampCountC(m, false, count, extV, fitWidth(m, barW));
                nH = clampCountC(m, true, Math.max(0, m.secondCount), extH, fitWidth(m, barW));
            } else {
                nV = clampCountC(m, false, count, Math.min(extV, extH), fitWidth(m, barW));
                nH = nV;
            }
            if (nV != 1 || nH != 1) {
                // Cuadricula: Sentido 1 = verticales ENTERAS, Sentido 2 = horizontales en TRAMOS.
                int s0 = m.innerSegments.size();
                double gapV = nV > 0 ? addPolygonBarsAtAngle(m, inVerts, 90.0, nV, barW, cutAngleFromPipe, sawAngle, null) : -1.0;
                List<ProjectModel.CutPiece> fullV = new ArrayList<>(m.innerSegments.subList(s0, m.innerSegments.size()));
                double gapH = nH > 0 ? addPolygonBarsAtAngle(m, inVerts, 0.0, nH, barW, cutAngleFromPipe, sawAngle, fullV) : -1.0;
                applyGridSpacing(m, nV, nH, gapV, gapH, barW);
                return;
            }
            double[][] vPoly = rotatePoly(inVerts, Math.toRadians(90.0));
            double[] yV = intersectPolygonHorizontal(vPoly, 0.0);
            List<ProjectModel.CutPiece> fullV = new ArrayList<>();
            if (yV != null) {
                double lenV = yV[1] - yV[0];
                ProjectModel.CutPiece vert = new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, lenV,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, yV[0], 0, yV[1]);
                m.innerSegments.add(vert);
                fullV.add(vert);
                m.cutList.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, lenV,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, 0, 0, 0));
            }
            double[] xH = intersectPolygonHorizontal(inVerts, 0.0);
            if (xH != null) {
                addSplitPieces(m, xH[0], 0, xH[1], 0, fullV, barW / 2.0, 90.0, "Cruz Hor.");
            }
            m.spacingAdvisory = "Cruz (+): 1 vertical entera y 1 horizontal en 2 tramos, con cortes a 90° (0° tronzadora).";
            return;
        }

        if (m.infillType == ProjectModel.InfillType.CROSS_X) {
            int rays = Math.min(40, Math.max(4, count)
                    + ((m.enableSecondDirection && m.secondCount > 0) ? m.secondCount : 0));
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
            int rays = Math.min(40, Math.max(3, count)
                    + ((m.enableSecondDirection && m.secondCount > 0) ? m.secondCount : 0));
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

        boolean s2On = m.enableSecondDirection && m.secondCount > 0;
        boolean s2Capable = m.infillType == ProjectModel.InfillType.VERTICAL
                || m.infillType == ProjectModel.InfillType.HORIZONTAL
                || m.infillType == ProjectModel.InfillType.DIAGONAL;
        if (count == 0 && !(s2On && s2Capable)) {
            m.spacingAdvisory = "Agrega barrotes para calcular separación.";
            return;
        }

        double rotDeg = 0.0;
        double otherRot = 90.0;
        if (m.infillType == ProjectModel.InfillType.VERTICAL) {
            rotDeg = 90.0;
            otherRot = 0.0;
        } else if (m.infillType == ProjectModel.InfillType.DIAGONAL) {
            rotDeg = 45.0;
            otherRot = -45.0;
        }

        // Sentido 1 = piezas ENTERAS; Sentido 2 = tramos entre las piezas del Sentido 1.
        count = clampCountC(m, false, count, polyExtent(inVerts, rotDeg), fitWidth(m, barW));
        List<ProjectModel.CutPiece> full = new ArrayList<>();
        if (count > 0) {
            double span = apothemIn * 2.0;
            double freeTotal = span - sum(widthsOf(m, templatePlan(m, count)));
            double gap = freeTotal / (count + 1);
            m.clearSpacingCm = gap;
            m.centerToCenterSpacingCm = gap + barW;
            updateSpacingAdvisory(m, gap, span, barW);

            int s0 = m.innerSegments.size();
            addPolygonBarsAtAngle(m, inVerts, rotDeg, count, barW, cutAngleFromPipe, sawAngle, null);
            full.addAll(m.innerSegments.subList(s0, m.innerSegments.size()));
        }
        if (s2On && s2Capable) {
            int c2 = clampCountC(m, true, m.secondCount, polyExtent(inVerts, otherRot), fitWidth(m, barW));
            if (c2 > 0) {
                double g2 = addPolygonBarsAtAngle(m, inVerts, otherRot, c2, barW, cutAngleFromPipe, sawAngle, full);
                if (m.infillType != ProjectModel.InfillType.DIAGONAL) {
                    m.clearSpacingSecondCm = g2;
                    appendSecondAdvisory(m);
                }
            }
        }
    }

    private static double addPolygonBarsAtAngle(ProjectModel m, double[][] inVerts, double rotDeg,
                                              int count, double barW, double cutAngleFromPipe, double sawAngle,
                                              List<ProjectModel.CutPiece> against) {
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
        boolean[] altP = templatePlan(m, count);
        boolean mixedP = anyAlt(altP);
        double[] centersP = null;
        double mixedGap = 0.0;
        if (mixedP) {
            // Plantilla A / B: luz libre pareja entre piezas de distinto ancho.
            double[] gapBox = new double[1];
            centersP = uniformCenters(0.0, maxY - minY, widthsOf(m, altP), gapBox);
            mixedGap = gapBox[0];
        }
        for (int i = 1; i <= count; i++) {
            double yLine = mixedP ? (minY + centersP[i - 1]) : (minY + i * stepY);
            boolean altPiece = altP[i - 1];
            double[] xRange = intersectPolygonHorizontal(rotVerts, yLine);
            if (xRange != null) {
                double len = xRange[1] - xRange[0];
                if (len > 1.0) {
                    double x1 = xRange[0] * cosR - yLine * sinR;
                    double y1 = xRange[0] * sinR + yLine * cosR;
                    double x2 = xRange[1] * cosR - yLine * sinR;
                    double y2 = xRange[1] * sinR + yLine * cosR;

                    if (against != null) {
                        double frameCut = (Math.abs(Math.abs(rotDeg) - 45.0) < 0.1) ? 45.0 : cutAngleFromPipe;
                        addSplitPieces(m, x1, y1, x2, y2, against, barW / 2.0, frameCut, "Tramo", altPiece);
                        continue;
                    }
                    String angleTag = (Math.abs(Math.abs(rotDeg) - 45.0) < 0.1)
                            ? "Ext. A/B: 45° tubo (45° tronz.) [Diagonal]"
                            : String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.)", cutAngleFromPipe, sawAngle);

                    m.innerSegments.add(newInterior(m, altPiece, len, angleTag, x1, y1, x2, y2));
                    addListRow(m, altPiece, 1, len, angleTag);
                }
            }
        }
        return mixedP ? Math.max(0.0, mixedGap) : Math.max(0.0, stepY - barW);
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
        CellRegion cell = buildConnectedCellRegion(seedX, seedY, hw, hh, walls, effHalfBar);
        return cell.projectBounds(nx, ny, effHalfBar);
    }

    private static double[] findConnectedPointAlongBar(double baseX, double baseY,
                                                       double ux, double uy,
                                                       double seedX, double seedY,
                                                       double hw, double hh,
                                                       List<double[]> walls, double effHalfBar) {
        CellRegion cell = buildConnectedCellRegion(seedX, seedY, hw, hh, walls, effHalfBar);
        double nx = -uy;
        double ny = ux;
        double targetProj = nx * baseX + ny * baseY;
        return cell.findBestAnchorAtProj(targetProj, ux, uy, nx, ny, walls, effHalfBar);
    }
}
