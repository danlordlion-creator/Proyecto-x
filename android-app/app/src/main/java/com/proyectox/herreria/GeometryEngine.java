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

        appendBrushStrokesSmart(m, m.innerWidthCm, m.innerHeightCm);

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

    /**
     * Detecta si el trazo es más recto (0° / 90°) o más diagonal (45° / 135°),
     * lo distribuye uniformemente en el espacio del trazo (sin forzar al centro del marco),
     * ajusta el inicio al poste más cercano y recorta al chocar con otro poste o marco.
     */
    private static void appendBrushStrokesSmart(ProjectModel m, double inW, double inH) {
        if (m.customStrokes.isEmpty()) return;
        double hw = inW / 2.0;
        double hh = inH / 2.0;
        double snapRadiusCm = Math.max(7.0, Math.min(inW, inH) * 0.09);

        // Guardar postes previos para detectar huecos/colisiones de forma limpia
        List<ProjectModel.CutPiece> existingPosts = new ArrayList<>(m.innerSegments);

        int totalPiecesAdded = 0;
        double lastGap = 0.0;

        for (int idx = 0; idx < m.customStrokes.size(); idx++) {
            ProjectModel.CustomStroke stroke = m.customStrokes.get(idx);
            if (stroke.pointsCm.size() < 2) continue;

            double[] p0 = stroke.pointsCm.get(0);
            double[] p1 = stroke.pointsCm.get(stroke.pointsCm.size() - 1);

            double dx = p1[0] - p0[0];
            double dy = p1[1] - p0[1];
            double drawLen = Math.hypot(dx, dy);
            if (drawLen < 1.5) continue;

            // Detectar si intenta dibujar recta (0°/90°) o diagonal (45°/135°)
            double snappedBaseDeg = detectStraightOrDiagonalDeg(dx, dy);
            int copies = Math.max(1, stroke.copies);
            double totalDeg = snappedBaseDeg + stroke.angleOffsetDeg + m.brushTiltAdjustDeg;
            double angRad = Math.toRadians(totalDeg);

            double ux = Math.cos(angRad);
            double uy = Math.sin(angRad);
            double nx = -uy;
            double ny = ux;

            // Calcular el ancho disponible a lo largo de la normal alrededor del punto dibujado
            double[] bounds = computeAvailableNormalSpan(p0[0], p0[1], nx, ny, inW, inH, existingPosts);
            double minOff = bounds[0];
            double maxOff = bounds[1];
            double availSpan = Math.max(10.0, maxOff - minOff);

            double step = (copies > 1) ? (availSpan / (copies + 1.0)) : 0.0;
            lastGap = (copies > 1) ? Math.max(0.0, step - m.infillFaceCm) : 0.0;

            double degAxis = Math.abs(totalDeg) % 90.0;
            double sawDeg = Math.abs(90.0 - degAxis);
            String modeLabel = (Math.abs(snappedBaseDeg % 90.0) < 1.0) ? "Recta" : "Diagonal";
            String desc = String.format(Locale.US,
                    "Ext. A/B: %.1f° tubo (%.1f° tronz.) [%s #%d]", degAxis, sawDeg, modeLabel, idx + 1);

            for (int c = 1; c <= copies; c++) {
                if (stroke.skippedIndices.contains(c)) continue;

                double offset;
                if (copies == 1) {
                    offset = 0.0;
                } else {
                    offset = minOff + c * step;
                }

                double ox = p0[0] + nx * offset;
                double oy = p0[1] + ny * offset;

                // Ajustar inicio al poste más cercano si está dentro del radio de snap
                double[] snappedStart = snapToNearestPostPoint(ox, oy, existingPosts, snapRadiusCm);
                double startX = (snappedStart != null) ? snappedStart[0] : (ox - ux * Math.max(drawLen, Math.hypot(inW, inH)));
                double startY = (snappedStart != null) ? snappedStart[1] : (oy - uy * Math.max(drawLen, Math.hypot(inW, inH)));

                // Si no hizo snap a un poste, arrancar desde el borde del marco o del espacio disponible
                if (snappedStart == null) {
                    double[] backClip = clipSegmentToBox(
                            ox, oy, ox - ux * Math.hypot(inW, inH) * 2.0, oy - uy * Math.hypot(inW, inH) * 2.0,
                            -hw, hw, -hh, hh
                    );
                    if (backClip != null) {
                        startX = backClip[2];
                        startY = backClip[3];
                    }
                }

                double maxRay = Math.hypot(inW, inH) * 2.0;
                double[] forwardClip = clipSegmentToBox(
                        startX, startY, startX + ux * maxRay, startY + uy * maxRay,
                        -hw, hw, -hh, hh
                );
                if (forwardClip == null) continue;

                // Recortar al primer poste que cruce hacia adelante
                double[] trimmed = trimRayAtNearestPost(
                        forwardClip[0], forwardClip[1], forwardClip[2], forwardClip[3],
                        ux, uy, existingPosts
                );

                double finalLen = Math.hypot(trimmed[2] - trimmed[0], trimmed[3] - trimmed[1]);
                if (finalLen >= 1.5) {
                    ProjectModel.CutPiece piece = new ProjectModel.CutPiece(
                            "Interior", m.infillProfileName, 1, finalLen, desc,
                            trimmed[0], trimmed[1], trimmed[2], trimmed[3]
                    );
                    piece.sourceStrokeIndex = idx;
                    piece.generatedMemberIndex = c;
                    m.innerSegments.add(piece);
                    m.cutList.add(new ProjectModel.CutPiece(
                            "Interior", m.infillProfileName, 1, finalLen, desc, 0, 0, 0, 0
                    ));
                    totalPiecesAdded++;
                }
            }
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

    /**
     * Si el trazo está más cerca de recta (0° / 90° / 180°) que de diagonal,
     * se endereza a recta; si está más cerca de diagonal (45° / 135°), se ajusta a diagonal.
     */
    private static double detectStraightOrDiagonalDeg(double dx, double dy) {
        double deg = Math.toDegrees(Math.atan2(dy, dx));
        double norm = ((deg % 180.0) + 180.0) % 180.0; // [0, 180)
        double dist0 = Math.min(norm, 180.0 - norm);
        double dist90 = Math.abs(norm - 90.0);
        double dist45 = Math.abs(norm - 45.0);
        double dist135 = Math.abs(norm - 135.0);

        double minStraight = Math.min(dist0, dist90);
        double minDiag = Math.min(dist45, dist135);

        if (minStraight <= minDiag) {
            return (dist0 <= dist90) ? 0.0 : 90.0;
        } else {
            return (dist45 <= dist135) ? 45.0 : 135.0;
        }
    }

    /**
     * Calcula el rango en la coordenada normal (relativa al punto inicial px, py)
     * dentro del marco y entre postes cercanos para distribuir las copias equitativamente.
     */
    private static double[] computeAvailableNormalSpan(double px, double py,
                                                   double nx, double ny,
                                                   double inW, double inH,
                                                   List<ProjectModel.CutPiece> existingPosts) {
        double hw = inW / 2.0;
        double hh = inH / 2.0;
        double pProj = px * nx + py * ny;

        // Límites del marco interior proyectados en la normal
        double[][] corners = new double[][]{{-hw, -hh}, {hw, -hh}, {hw, hh}, {-hw, hh}};
        double boxMin = Double.MAX_VALUE;
        double boxMax = -Double.MAX_VALUE;
        for (double[] c : corners) {
            double proj = c[0] * nx + c[1] * ny;
            if (proj < boxMin) boxMin = proj;
            if (proj > boxMax) boxMax = proj;
        }

        double leftBound = boxMin;
        double rightBound = boxMax;

        // Si hay postes existentes, buscar los vecinos más cercanos a cada lado del punto dibujado
        for (ProjectModel.CutPiece post : existingPosts) {
            double midX = (post.x1 + post.x2) / 2.0;
            double midY = (post.y1 + post.y2) / 2.0;
            double proj = midX * nx + midY * ny;
            if (proj < pProj - 2.0 && proj > leftBound) {
                leftBound = proj;
            } else if (proj > pProj + 2.0 && proj < rightBound) {
                rightBound = proj;
            }
        }

        double margin = Math.max(2.0, mFaceMargin(inW, inH));
        double minOff = Math.max(boxMin + margin, leftBound + margin) - pProj;
        double maxOff = Math.min(boxMax - margin, rightBound - margin) - pProj;

        if (maxOff - minOff < 12.0) {
            minOff = (boxMin + margin) - pProj;
            maxOff = (boxMax - margin) - pProj;
        }
        return new double[]{minOff, maxOff};
    }

    private static double mFaceMargin(double inW, double inH) {
        return Math.min(inW, inH) * 0.04;
    }

    private static double[] snapToNearestPostPoint(double x, double y, List<ProjectModel.CutPiece> posts, double maxDist) {
        double bestD = maxDist;
        double[] bestPt = null;
        for (ProjectModel.CutPiece p : posts) {
            double vx = p.x2 - p.x1;
            double vy = p.y2 - p.y1;
            double lenSq = vx * vx + vy * vy;
            double t = (lenSq > 1e-6) ? (((x - p.x1) * vx + (y - p.y1) * vy) / lenSq) : 0.0;
            t = Math.max(0.0, Math.min(1.0, t));
            double px = p.x1 + t * vx;
            double py = p.y1 + t * vy;
            double d = Math.hypot(x - px, y - py);
            if (d < bestD) {
                bestD = d;
                bestPt = new double[]{px, py};
            }
        }
        return bestPt;
    }

    private static double[] trimRayAtNearestPost(double x1, double y1, double x2, double y2,
                                                 double ux, double uy,
                                                 List<ProjectModel.CutPiece> posts) {
        double bestT = Math.hypot(x2 - x1, y2 - y1);
        for (ProjectModel.CutPiece p : posts) {
            double[] hit = segmentIntersect(x1, y1, x2, y2, p.x1, p.y1, p.x2, p.y2);
            if (hit != null) {
                double dist = Math.hypot(hit[0] - x1, hit[1] - y1);
                if (dist > 2.5 && dist < bestT) {
                    bestT = dist;
                }
            }
        }
        return new double[]{x1, y1, x1 + ux * bestT, y1 + uy * bestT};
    }

    private static double[] segmentIntersect(double ax, double ay, double bx, double by,
                                             double cx, double cy, double dx, double dy) {
        double rxs = (bx - ax) * (dy - cy) - (by - ay) * (dx - cx);
        if (Math.abs(rxs) < 1e-7) return null;
        double t = ((cx - ax) * (dy - cy) - (cy - ay) * (dx - cx)) / rxs;
        double u = ((cx - ax) * (by - ay) - (cy - ay) * (bx - ax)) / rxs;
        if (t >= 0.0 && t <= 1.0 && u >= 0.0 && u <= 1.0) {
            return new double[]{ax + t * (bx - ax), ay + t * (by - ay)};
        }
        return null;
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
}
