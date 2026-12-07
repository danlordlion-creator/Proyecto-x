package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class GeometryEngine {

    private static final double INCH_TO_CM = 2.54;
    private static final double MIN_CLEARANCE_CM = 1.0;

    public static void calculate(ProjectModel model) {
        if (model == null) return;

        double wIn = Math.max(1.0, model.widthCm);
        double hIn = Math.max(1.0, model.heightCm);
        model.widthCm = Math.max(2.0, model.widthCm);
        model.heightCm = Math.max(2.0, model.heightCm);

        double sideAFace = Math.max(0.1, model.frameSideAIn) * INCH_TO_CM;
        double sideBFace = Math.max(0.1, model.frameSideBIn) * INCH_TO_CM;
        if (model.frameEdgeOn) {
            model.frameFaceCm = Math.max(sideAFace, sideBFace);
            model.frameDepthCm = Math.min(sideAFace, sideBFace);
        } else {
            model.frameFaceCm = Math.min(sideAFace, sideBFace);
            model.frameDepthCm = Math.max(sideAFace, sideBFace);
        }

        double infACm = Math.max(0.1, model.infillSideAIn) * INCH_TO_CM;
        double infBCm = Math.max(0.1, model.infillSideBIn) * INCH_TO_CM;
        if (model.infillEdgeOn) {
            model.infillFaceCm = Math.max(infACm, infBCm);
            model.infillDepthCm = Math.min(infACm, infBCm);
        } else {
            model.infillFaceCm = Math.min(infACm, infBCm);
            model.infillDepthCm = Math.max(infACm, infBCm);
        }

        double outerW = model.isOuterMeasure ? model.widthCm : model.widthCm + 2.0 * model.frameFaceCm;
        double outerH = model.isOuterMeasure ? model.heightCm : model.heightCm + 2.0 * model.frameFaceCm;
        model.innerWidthCm = Math.max(1.0, outerW - 2.0 * model.frameFaceCm);
        model.innerHeightCm = Math.max(1.0, outerH - 2.0 * model.frameFaceCm);

        model.outerSegments = new ArrayList<>();
        model.innerSegments = new ArrayList<>();
        model.cutList = new ArrayList<>();

        buildFrame(model, outerW, outerH);
        buildInfillAndStrokes(model);

        double kerfCm = Math.max(0.0, model.kerfMm) / 10.0;
        double stockLenCm = Math.max(50.0, model.frameStockLenM * 100.0);
        double infStockLenCm = Math.max(50.0, model.infillStockLenM * 100.0);

        List<ProjectModel.CutPiece> framePieces = new ArrayList<>();
        List<ProjectModel.CutPiece> infillPieces = new ArrayList<>();
        for (ProjectModel.CutPiece cp : model.cutList) {
            if ("MARCO".equals(cp.group)) {
                framePieces.add(cp);
            } else {
                infillPieces.add(cp);
            }
        }

        model.frameStockResult = optimizeStock(
                "Marco Principal",
                model.frameProfileName + " (" + model.frameGauge + ")",
                framePieces,
                stockLenCm,
                kerfCm,
                model.minUsableScrapCm,
                model.frameStockPrice
        );

        if (!infillPieces.isEmpty()) {
            model.infillStockResult = optimizeStock(
                    "Relleno / Barrotes",
                    model.infillProfileName + " (" + model.infillGauge + ")",
                    infillPieces,
                    infStockLenCm,
                    kerfCm,
                    model.minUsableScrapCm,
                    model.infillStockPrice
            );
        } else {
            model.infillStockResult = null;
        }

        model.totalPurchaseCost = model.frameStockResult.purchaseCost
                + (model.infillStockResult != null ? model.infillStockResult.purchaseCost : 0.0);
        model.totalExtrasCost = Math.max(0.0, model.laborCost)
                + Math.max(0.0, model.consumablesCost)
                + Math.max(0.0, model.paintCost);
        model.totalProjectQuote = model.totalPurchaseCost + model.totalExtrasCost;
    }

    private static void buildFrame(ProjectModel model, double outerW, double outerH) {
        int sides = model.shape != null ? model.shape.sides : 4;
        double halfW = outerW * 0.5;
        double halfH = outerH * 0.5;

        if (sides == 4) {
            double x0 = -halfW, x1 = halfW;
            double y0 = -halfH, y1 = halfH;
            String angDesc = model.frameMitreCut ? "45° / 45° (Inglete)" : "90° / 90° (Tope)";

            addSegment(model.outerSegments, x0, y0, x1, y0);
            addSegment(model.outerSegments, x1, y0, x1, y1);
            addSegment(model.outerSegments, x1, y1, x0, y1);
            addSegment(model.outerSegments, x0, y1, x0, y0);

            double ix0 = -model.innerWidthCm * 0.5;
            double ix1 = model.innerWidthCm * 0.5;
            double iy0 = -model.innerHeightCm * 0.5;
            double iy1 = model.innerHeightCm * 0.5;

            addSegment(model.innerSegments, ix0, iy0, ix1, iy0);
            addSegment(model.innerSegments, ix1, iy0, ix1, iy1);
            addSegment(model.innerSegments, ix1, iy1, ix0, iy1);
            addSegment(model.innerSegments, ix0, iy1, ix0, iy0);

            double hLen = model.frameMitreCut ? outerW : Math.max(1.0, outerW - 2.0 * model.frameFaceCm);
            double vLen = model.frameMitreCut ? outerH : outerH;

            model.cutList.add(new ProjectModel.CutPiece("MARCO", model.frameProfileName, 2, hLen, angDesc, x0, y0, x1, y0));
            model.cutList.add(new ProjectModel.CutPiece("MARCO", model.frameProfileName, 2, vLen, angDesc, x1, y0, x1, y1));

            model.cornerAngleSummary = String.format(Locale.US, "Rectángulo %d lados | Corte: %s", sides, angDesc);
        } else {
            double rx = halfW;
            double ry = halfH;
            double irx = Math.max(0.5, rx - model.frameFaceCm);
            double iry = Math.max(0.5, ry - model.frameFaceCm);
            double interiorDeg = ((sides - 2.0) * 180.0) / sides;
            double mitreDeg = 90.0 - (interiorDeg * 0.5);

            double[][] outerPts = new double[sides][2];
            double[][] innerPts = new double[sides][2];
            for (int i = 0; i < sides; i++) {
                double ang = Math.toRadians((360.0 / sides) * i - 90.0);
                outerPts[i][0] = Math.cos(ang) * rx;
                outerPts[i][1] = Math.sin(ang) * ry;
                innerPts[i][0] = Math.cos(ang) * irx;
                innerPts[i][1] = Math.sin(ang) * iry;
            }

            String angDesc = String.format(Locale.US, "Inglete %.1f° (Áng. int %.1f°)", mitreDeg, interiorDeg);
            for (int i = 0; i < sides; i++) {
                int next = (i + 1) % sides;
                double[] pA = outerPts[i];
                double[] pB = outerPts[next];
                addSegment(model.outerSegments, pA[0], pA[1], pB[0], pB[1]);

                double[] ipA = innerPts[i];
                double[] ipB = innerPts[next];
                addSegment(model.innerSegments, ipA[0], ipA[1], ipB[0], ipB[1]);

                double len = Math.hypot(pB[0] - pA[0], pB[1] - pA[1]);
                model.cutList.add(new ProjectModel.CutPiece("MARCO", model.frameProfileName, 1, len, angDesc, pA[0], pA[1], pB[0], pB[1]));
            }

            model.cornerAngleSummary = String.format(Locale.US, "Polígono %d lados | %s", sides, angDesc);
        }
    }

    private static void buildInfillAndStrokes(ProjectModel model) {
        double innerW = model.innerWidthCm;
        double innerH = model.innerHeightCm;
        double halfW = innerW * 0.5;
        double halfH = innerH * 0.5;
        double barFace = Math.max(0.2, model.infillFaceCm);

        int requestedCount = Math.max(0, model.infillCount);
        int maxBySpan = Math.max(0, (int) Math.floor((Math.max(innerW, innerH) + MIN_CLEARANCE_CM) / (barFace + MIN_CLEARANCE_CM)));
        int effectiveCount = Math.min(requestedCount, maxBySpan);

        model.clearSpacingCm = 0.0;
        model.centerToCenterSpacingCm = 0.0;
        model.spacingAdvisory = "Sin barrotes activos.";

        if (model.infillType != null && model.infillType != ProjectModel.InfillType.NONE && effectiveCount > 0) {
            switch (model.infillType) {
                case VERTICAL: {
                    double span = innerW;
                    int n = effectiveCount;
                    double spacing = (span - n * barFace) / (n + 1.0);
                    if (spacing < MIN_CLEARANCE_CM) {
                        n = Math.max(1, (int) Math.floor((span - MIN_CLEARANCE_CM) / (barFace + MIN_CLEARANCE_CM)));
                        spacing = (span - n * barFace) / (n + 1.0);
                    }
                    model.clearSpacingCm = Math.max(0.0, spacing);
                    model.centerToCenterSpacingCm = model.clearSpacingCm + barFace;
                    for (int i = 0; i < n; i++) {
                        double x = -halfW + model.clearSpacingCm + barFace * 0.5 + i * model.centerToCenterSpacingCm;
                        model.cutList.add(new ProjectModel.CutPiece("RELLENO", model.infillProfileName, 1, innerH, "90° / 90°", x, -halfH, x, halfH));
                    }
                    model.spacingAdvisory = String.format(Locale.US, "Verticales: %d | Claro: %.2f cm | Centro: %.2f cm", n, model.clearSpacingCm, model.centerToCenterSpacingCm);
                    break;
                }
                case HORIZONTAL: {
                    double span = innerH;
                    int n = effectiveCount;
                    double spacing = (span - n * barFace) / (n + 1.0);
                    if (spacing < MIN_CLEARANCE_CM) {
                        n = Math.max(1, (int) Math.floor((span - MIN_CLEARANCE_CM) / (barFace + MIN_CLEARANCE_CM)));
                        spacing = (span - n * barFace) / (n + 1.0);
                    }
                    model.clearSpacingCm = Math.max(0.0, spacing);
                    model.centerToCenterSpacingCm = model.clearSpacingCm + barFace;
                    for (int i = 0; i < n; i++) {
                        double y = -halfH + model.clearSpacingCm + barFace * 0.5 + i * model.centerToCenterSpacingCm;
                        model.cutList.add(new ProjectModel.CutPiece("RELLENO", model.infillProfileName, 1, innerW, "90° / 90°", -halfW, y, halfW, y));
                    }
                    model.spacingAdvisory = String.format(Locale.US, "Horizontales: %d | Claro: %.2f cm | Centro: %.2f cm", n, model.clearSpacingCm, model.centerToCenterSpacingCm);
                    break;
                }
                case DIAGONAL: {
                    int n = effectiveCount;
                    double diagLen = Math.hypot(innerW, innerH);
                    double step = diagLen / (n + 1.0);
                    model.centerToCenterSpacingCm = step;
                    model.clearSpacingCm = Math.max(MIN_CLEARANCE_CM, step - barFace);
                    for (int i = 1; i <= n; i++) {
                        double offset = -halfW + (innerW * i) / (n + 1.0);
                        double x1 = Math.max(-halfW, offset - halfH);
                        double y1 = -halfH;
                        double x2 = Math.min(halfW, offset + halfH);
                        double y2 = halfH;
                        double len = Math.hypot(x2 - x1, y2 - y1);
                        if (len > 1.0) {
                            model.cutList.add(new ProjectModel.CutPiece("RELLENO", model.infillProfileName, 1, len, "45° / 45°", x1, y1, x2, y2));
                        }
                    }
                    model.spacingAdvisory = String.format(Locale.US, "Diagonales: %d | Claro mín: %.2f cm", n, model.clearSpacingCm);
                    break;
                }
                case CROSS_HV: {
                    int n = effectiveCount;
                    model.clearSpacingCm = Math.max(MIN_CLEARANCE_CM, (innerW - n * barFace) / (n + 1.0));
                    model.centerToCenterSpacingCm = model.clearSpacingCm + barFace;
                    for (int i = 0; i < n; i++) {
                        double x = -halfW + (innerW * (i + 1.0)) / (n + 1.0);
                        model.cutList.add(new ProjectModel.CutPiece("RELLENO", model.infillProfileName, 1, innerH, "90° / 90°", x, -halfH, x, halfH));
                    }
                    int n2 = model.enableSecondDirection ? Math.max(1, model.secondCount) : n;
                    for (int j = 0; j < n2; j++) {
                        double y = -halfH + (innerH * (j + 1.0)) / (n2 + 1.0);
                        model.cutList.add(new ProjectModel.CutPiece("RELLENO", model.infillProfileName, 1, innerW, "90° / 90°", -halfW, y, halfW, y));
                    }
                    model.spacingAdvisory = String.format(Locale.US, "Cruz (+): %dV x %dH | Claro: %.2f cm", n, n2, model.clearSpacingCm);
                    break;
                }
                case CROSS_X: {
                    double d1 = Math.hypot(innerW, innerH);
                    model.cutList.add(new ProjectModel.CutPiece("RELLENO", model.infillProfileName, 1, d1, "Inglete X", -halfW, -halfH, halfW, halfH));
                    model.cutList.add(new ProjectModel.CutPiece("RELLENO", model.infillProfileName, 1, d1, "Inglete X", -halfW, halfH, halfW, -halfH));
                    model.clearSpacingCm = MIN_CLEARANCE_CM;
                    model.centerToCenterSpacingCm = d1 * 0.5;
                    model.spacingAdvisory = "Equis (X) diagonal completa esquina a esquina.";
                    break;
                }
                case PIZZA_RADIAL: {
                    int rays = Math.max(3, effectiveCount);
                    double radius = Math.min(halfW, halfH);
                    for (int i = 0; i < rays; i++) {
                        double ang = (2.0 * Math.PI * i) / rays;
                        double x2 = Math.cos(ang) * halfW;
                        double y2 = Math.sin(ang) * halfH;
                        double len = Math.hypot(x2, y2);
                        if (len > 1.0) {
                            model.cutList.add(new ProjectModel.CutPiece("RELLENO", model.infillProfileName, 1, len, "Radial", 0.0, 0.0, x2, y2));
                        }
                    }
                    model.clearSpacingCm = MIN_CLEARANCE_CM;
                    model.centerToCenterSpacingCm = radius / rays;
                    model.spacingAdvisory = String.format(Locale.US, "Radial: %d radios al centro.", rays);
                    break;
                }
                case CUSTOM_BRUSH:
                default: {
                    model.spacingAdvisory = "Modo pincel activo.";
                    break;
                }
            }
        } else if (requestedCount > effectiveCount) {
            model.spacingAdvisory = String.format(Locale.US, "Ajustado por holgura mínima de %.1f cm.", MIN_CLEARANCE_CM);
        }

        double maxSpan = Math.max(1.0, Math.max(innerW, innerH));
        model.maxAllowedCopiesForActiveStroke = Math.max(1, Math.min(40, (int) Math.floor(maxSpan / (barFace + MIN_CLEARANCE_CM))));

        if (!model.customStrokes.isEmpty()) {
            for (int sIdx = 0; sIdx < model.customStrokes.size(); sIdx++) {
                ProjectModel.CustomStroke stroke = model.customStrokes.get(sIdx);
                if (stroke == null || stroke.pointsCm.size() < 2) continue;
                int copies = Math.max(1, Math.min(stroke.copies, model.maxAllowedCopiesForActiveStroke));
                double stepShift = Math.max(barFace + MIN_CLEARANCE_CM, innerW / Math.max(1.0, copies + 1.0));
                double radTilt = Math.toRadians(model.brushTiltAdjustDeg + stroke.angleOffsetDeg);

                for (int c = 0; c < copies; c++) {
                    if (stroke.skippedIndices.contains(c)) continue;
                    double dxShift = (c - (copies - 1) * 0.5) * stepShift;
                    for (int p = 0; p < stroke.pointsCm.size() - 1; p++) {
                        double[] a = stroke.pointsCm.get(p);
                        double[] b = stroke.pointsCm.get(p + 1);
                        double x1 = clamp(a[0] * Math.cos(radTilt) - a[1] * Math.sin(radTilt) + dxShift, -halfW, halfW);
                        double y1 = clamp(a[0] * Math.sin(radTilt) + a[1] * Math.cos(radTilt), -halfH, halfH);
                        double x2 = clamp(b[0] * Math.cos(radTilt) - b[1] * Math.sin(radTilt) + dxShift, -halfW, halfW);
                        double y2 = clamp(b[0] * Math.sin(radTilt) + b[1] * Math.cos(radTilt), -halfH, halfH);
                        double len = Math.hypot(x2 - x1, y2 - y1);
                        if (len >= 0.5) {
                            ProjectModel.CutPiece piece = new ProjectModel.CutPiece("RELLENO", model.infillProfileName, 1, len, "Trazo", x1, y1, x2, y2);
                            piece.sourceStrokeIndex = sIdx;
                            piece.generatedMemberIndex = c;
                            model.cutList.add(piece);
                        model.innerSegments.add(piece);
                        }
                    }
                }
            }
        }
    }

    private static ProjectModel.StockResult optimizeStock(
            String roleTitle,
            String profileDesc,
            List<ProjectModel.CutPiece> pieces,
            double stockLenCm,
            double kerfCm,
            double minUsableScrapCm,
            double stockPrice
    ) {
        ProjectModel.StockResult sr = new ProjectModel.StockResult();
        sr.roleTitle = roleTitle;
        sr.profileDesc = profileDesc;
        sr.stockLengthCm = stockLenCm;

        List<Double> expandedLengths = new ArrayList<>();
        double totalNet = 0.0;
        for (ProjectModel.CutPiece cp : pieces) {
            int qty = Math.max(1, cp.quantity);
            double len = Math.min(stockLenCm, Math.max(0.1, cp.lengthCm));
            for (int i = 0; i < qty; i++) {
                expandedLengths.add(len);
                totalNet += len;
            }
        }
        expandedLengths.sort(Comparator.reverseOrder());

        List<List<Double>> bars = new ArrayList<>();
        List<Double> barUsedWithKerf = new ArrayList<>();

        for (double len : expandedLengths) {
            boolean placed = false;
            for (int b = 0; b < bars.size(); b++) {
                double currentUsed = barUsedWithKerf.get(b);
                double needed = (bars.get(b).isEmpty() ? 0.0 : kerfCm) + len;
                if (currentUsed + needed <= stockLenCm + 1e-6) {
                    bars.get(b).add(len);
                    barUsedWithKerf.set(b, currentUsed + needed);
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                List<Double> newBar = new ArrayList<>();
                newBar.add(len);
                bars.add(newBar);
                barUsedWithKerf.add(len);
            }
        }

        double usableScrap = 0.0;
        double wasteScrap = 0.0;
        for (int b = 0; b < bars.size(); b++) {
            double rem = Math.max(0.0, stockLenCm - barUsedWithKerf.get(b));
            if (rem >= minUsableScrapCm) {
                usableScrap += rem;
            } else {
                wasteScrap += rem;
            }
            StringBuilder sb = new StringBuilder();
            sb.append(String.format(Locale.US, "Tramo %d [%.0f cm]: ", b + 1, stockLenCm));
            for (int i = 0; i < bars.get(b).size(); i++) {
                if (i > 0) sb.append(" + ");
                sb.append(String.format(Locale.US, "%.1f cm", bars.get(b).get(i)));
            }
            sb.append(String.format(Locale.US, " (Resta: %.1f cm)", rem));
            sr.barLayouts.add(sb.toString());
        }

        sr.stockBarsNeeded = bars.size();
        sr.totalUsedNetCm = totalNet;
        sr.usableScrapCm = usableScrap;
        sr.wasteScrapCm = wasteScrap;
        sr.purchaseCost = sr.stockBarsNeeded * Math.max(0.0, stockPrice);
        double totalPurchasedCm = sr.stockBarsNeeded * stockLenCm;
        sr.netMaterialCost = totalPurchasedCm > 0.0 ? sr.purchaseCost * (totalNet / totalPurchasedCm) : 0.0;
        return sr;
    }

    private static void addSegment(List<ProjectModel.CutPiece> list, double x1, double y1, double x2, double y2) {
        double len = Math.hypot(x2 - x1, y2 - y1);
        list.add(new ProjectModel.CutPiece("MARCO", "", 1, len, "", x1, y1, x2, y2));
    }

    private static double clamp(double val, double min, double max) {
        return Math.max(min, Math.min(max, val));
    }
}
