p = "android-app/app/src/main/java/com/proyectox/herreria/GeometryEngine.java"
s = open(p, encoding="utf-8").read()

old_span_calc = """            double[] spanBounds = computeConnectedSpanBounds(
                    sMidX, sMidY, hw, hh, ux, uy, nx, ny, allWalls, effHalfBar
            );
            double minSpanProj = spanBounds[0];
            double maxSpanProj = spanBounds[1];
            double measuredSpan = Math.max(0.0, maxSpanProj - minSpanProj);
            double clearSpan = (measuredSpan > barW) ? measuredSpan : Math.max(barW + minGap, measuredSpan);

            int maxByClear = Math.max(1, (int) Math.floor((clearSpan - minGap) / (barW + minGap)));
            maxByClear = Math.min(40, maxByClear);
            if (idx == activeIdx) {
                activeMaxCopies = maxByClear;
            }

            int requestedCopies = Math.max(1, stroke.copies);
            int allowedCopies = Math.max(1, Math.min(Math.min(40, requestedCopies), maxByClear));

            // S = N * barW + (N + 1) * gap  =>  gap = (S - N * barW) / (N + 1)
            double uniformGap = Math.max(0.0, (clearSpan - allowedCopies * barW) / (allowedCopies + 1.0));"""

new_span_calc = """            double[] spanBounds = computeConnectedSpanBounds(
                    sMidX, sMidY, hw, hh, ux, uy, nx, ny, allWalls, effHalfBar
            );
            double minSpanProj = spanBounds[0];
            double maxSpanProj = spanBounds[1];
            double measuredSpan = Math.max(0.0, maxSpanProj - minSpanProj);
            // Si el trazo es diagonal dentro de un compartimento, el ancho perpendicular efectivo
            // real no puede exceder el claro medido en el vano.
            double clearSpan = Math.max(barW + minGap, measuredSpan);

            int maxByClear = Math.max(1, (int) Math.floor((clearSpan - minGap) / (barW + minGap)));
            maxByClear = Math.min(40, maxByClear);
            if (idx == activeIdx) {
                activeMaxCopies = maxByClear;
            }

            int requestedCopies = Math.max(1, stroke.copies);
            int allowedCopies = Math.max(1, Math.min(Math.min(40, requestedCopies), maxByClear));

            // Reparto uniforme exacto: clearSpan = N * barW + (N + 1) * gap
            double uniformGap = Math.max(0.0, (clearSpan - allowedCopies * barW) / (allowedCopies + 1.0));"""

assert old_span_calc in s, "No se encontro old_span_calc"
s = s.replace(old_span_calc, new_span_calc, 1)

# Ajustar el cálculo de gap real a partir de las piezas realmente colocadas en el grupo
old_after_loop = """            if (placedInStroke > 0) {
                fallbackGap += uniformGap;
                fallbackSamples++;
                if (idx == activeIdx) {
                    activeGroupGap = uniformGap;
                    hasActiveGroupGap = true;
                    ProjectModel.CutPiece samplePc = strokeGenerated.get(strokeGenerated.size() / 2);
                    activeAngA = samplePc.cutAngleADeg;
                    activeAngB = samplePc.cutAngleBDeg;
                }
            }"""

new_after_loop = """            if (placedInStroke > 0) {
                double minPlacedProj = Double.MAX_VALUE;
                double maxPlacedProj = -Double.MAX_VALUE;
                for (ProjectModel.CutPiece pc : strokeGenerated) {
                    double pmx = (pc.x1 + pc.x2) * 0.5;
                    double pmy = (pc.y1 + pc.y2) * 0.5;
                    double pr = nx * pmx + ny * pmy;
                    if (pr - halfBar < minPlacedProj) minPlacedProj = pr - halfBar;
                    if (pr + halfBar > maxPlacedProj) maxPlacedProj = pr + halfBar;
                }
                double occupiedSpan = Math.max(placedInStroke * barW, maxPlacedProj - minPlacedProj);
                double effectiveClear = Math.max(occupiedSpan + minGap, Math.min(clearSpan, occupiedSpan + (placedInStroke + 1) * uniformGap));
                double realGroupGap = (placedInStroke > 0)
                        ? Math.max(0.0, (effectiveClear - placedInStroke * barW) / (placedInStroke + 1.0))
                        : uniformGap;

                fallbackGap += realGroupGap;
                fallbackSamples++;
                if (idx == activeIdx) {
                    activeGroupGap = realGroupGap;
                    hasActiveGroupGap = true;
                    ProjectModel.CutPiece samplePc = strokeGenerated.get(strokeGenerated.size() / 2);
                    activeAngA = samplePc.cutAngleADeg;
                    activeAngB = samplePc.cutAngleBDeg;
                }
            }"""

assert old_after_loop in s, "No se encontro old_after_loop"
s = s.replace(old_after_loop, new_after_loop, 1)

assert s.count("{") - s.count("}") == 0, "Desbalance de llaves"
open(p, "w", encoding="utf-8").write(s)
print("OK_REAL_SPACING_FINAL")
