package com.proyectox.herreria;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class BlueprintPdfExporter {

    private static final int PAGE_W = 612;
    private static final int PAGE_H = 792;

    // Columnas de la tabla de cortes
    private static final float COL_NUM = 42f;
    private static final float COL_QTY = 76f;
    private static final float COL_GROUP = 108f;
    private static final float COL_PROFILE = 160f;
    private static final float COL_LEN = 268f;
    private static final float COL_ANGLES = 330f;
    private static final float COL_RIGHT = 574f;

    /** Recuadro del dibujo en la hoja de taller (lo comparte el editor de cotas para verse igual al PDF). */
    static final float DRAW_L = 34f;
    static final float DRAW_T = 88f;
    static final float DRAW_R = 340f;
    static final float DRAW_B = 326f;

    /** Margen interior del dibujo: mas grande cuando hay cotas que no caben dentro de los espacios. */
    static float designPad(ProjectModel m, List<GapDimensions.Gap> gaps) {
        float pad = 18f;
        if (gaps != null && !gaps.isEmpty()) {
            float[] t0 = PdfDesignPainter.transform(m, DRAW_L, DRAW_T, DRAW_R, DRAW_B, 18f);
            if (PdfDesignPainter.gapsNeedOutside(gaps, t0[0])) {
                pad = Math.max(40f, PdfDesignPainter.outsidePad(gaps, t0[0]));
            } else if (PdfDesignPainter.gapsBlocked(gaps, t0, PdfDesignPainter.labelCircles(m, t0))) {
                // Alguna cota quedaria tapada por un numero de pieza: se deja lugar afuera para sacarla.
                pad = 40f;
            }
        }
        return pad;
    }

    public static File exportBlueprint(Context context, ProjectModel m, boolean includePrices) throws Exception {
        CompanyProfile company = CompanyProfile.load(context);
        PdfDocument doc = new PdfDocument();
        writePages(doc, 1, company, m, includePrices);
        File dir = new File(context.getCacheDir(), "planos");
        if (!dir.exists()) dir.mkdirs();
        File outFile = new File(dir, "Plano_ProyectoX_" + System.currentTimeMillis() + ".pdf");
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            doc.writeTo(fos);
        }
        doc.close();
        return outFile;
    }

    /** Escribe las hojas de taller de un diseño a partir de la hoja startPage y regresa el siguiente numero de hoja. */
    static int writePages(PdfDocument doc, int startPage, CompanyProfile company, ProjectModel m, boolean includePrices) {
        int pageNo = startPage;
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create());
        Canvas c = page.getCanvas();

        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setColor(Color.BLACK);
        border.setStrokeWidth(1.5f);

        Paint thin = new Paint(Paint.ANTI_ALIAS_FLAG);
        thin.setStyle(Paint.Style.STROKE);
        thin.setColor(Color.parseColor("#CBD5E1"));
        thin.setStrokeWidth(0.6f);

        Paint titleP = new Paint(Paint.ANTI_ALIAS_FLAG);
        titleP.setColor(Color.BLACK);
        titleP.setTextSize(14f);
        titleP.setFakeBoldText(true);

        Paint headerP = new Paint(Paint.ANTI_ALIAS_FLAG);
        headerP.setColor(Color.BLACK);
        headerP.setTextSize(10f);
        headerP.setFakeBoldText(true);

        Paint bodyP = new Paint(Paint.ANTI_ALIAS_FLAG);
        bodyP.setColor(Color.DKGRAY);
        bodyP.setTextSize(8.5f);

        Paint dimP = new Paint(Paint.ANTI_ALIAS_FLAG);
        dimP.setColor(Color.parseColor("#0B5394"));
        dimP.setTextSize(8.5f);
        dimP.setFakeBoldText(true);

        drawHeader(c, m, company, border, titleP, bodyP, dimP);

        // ---------------- Dibujo con numeracion ----------------
        float drawLeft = 34f, drawTop = 88f, drawRight = 340f, drawBottom = 355f;
        c.drawRect(drawLeft, drawTop, drawRight, drawBottom, border);
        // Cotas de los espacios entre postes: las que dejo el usuario en el editor, o las automaticas
        // (una por tramo de espacios iguales y misma orientacion) si no se edito nada.
        List<GapDimensions.Gap> gaps = (m.pdfGaps != null) ? m.pdfGaps : GapDimensions.compute(m);
        float designPad = designPad(m, gaps);
        float[] designTf = PdfDesignPainter.drawDesign(c, m, drawLeft, drawTop, drawRight, 326f, designPad, true);
        if (!gaps.isEmpty()) {
            // Los numeros de las piezas si salen en el PDF: la cota que quede tapada por un numero se pasa
            // por fuera del marco.
            PdfDesignPainter.drawGapDims(c, m, gaps, designTf, drawLeft, drawTop, drawRight, 326f,
                    PdfDesignPainter.labelCircles(m, designTf));
            boolean anyCenter = false;
            for (GapDimensions.Gap g : gaps) {
                if (g.centerToCenter) anyCenter = true;
            }
            Paint legend = new Paint(Paint.ANTI_ALIAS_FLAG);
            legend.setColor(Color.parseColor("#0E7490"));
            legend.setTextSize(6.5f);
            c.drawText(anyCenter ? "Cotas entre postes (cm)  ·  c/c = de centro a centro" : "Cotas entre postes (cm)",
                    42, 99, legend);
        }

        boolean anyAltPiece = false;
        for (ProjectModel.CutPiece ip : m.innerSegments) {
            if (ip.alt) {
                anyAltPiece = true;
                break;
            }
        }
        if (anyAltPiece) {
            Paint altLegend = new Paint(Paint.ANTI_ALIAS_FLAG);
            altLegend.setColor(Color.parseColor("#047857"));
            altLegend.setTextSize(6.5f);
            altLegend.setTextAlign(Paint.Align.RIGHT);
            c.drawText("Verde = material alterno", drawRight - 6f, 99, altLegend);
        }
        if (m.shape.isCube()) {
            Paint face = new Paint(Paint.ANTI_ALIAS_FLAG);
            face.setColor(Color.parseColor("#0F172A"));
            face.setTextSize(7f);
            face.setFakeBoldText(true);
            face.setTextAlign(Paint.Align.RIGHT);
            c.drawText(cubeFaceTitle(CubeBox.FACE_FRONT), drawRight - 6f, anyAltPiece ? 108 : 99, face);
        }

        if (m.shape.isHelical()) {
            c.drawText(PdfDesignPainter.fit(String.format(Locale.US, "Un peldaño de %d | Ancho mayor %.1f cm | Ø %.0f cm | Sube %.1f cm",
                    m.helSteps, m.helTreadWideCm, m.helDiamCm, m.helRiseCm), dimP, drawRight - 50f), 42, 336, dimP);
        } else if (m.shape.isStraightStair() && m.straightData != null) {
            StraightStair.Data sd = m.straightData;
            c.drawText(PdfDesignPainter.fitShrink(String.format(Locale.US,
                    "Un peldaño de %d | %.1f x %.1f cm (%s x huella) | Sube %.1f cm | Avanza %.1f cm | %.0f°",
                    sd.n, sd.stepLen, sd.stepDepth, sd.layout == 0 ? "largo entre zancas" : "largo",
                    sd.rise, sd.going, sd.angleDeg), dimP, drawRight - 46f, 6f), 42, 336, dimP);
        } else if (m.shape.isCube() && m.cubeData != null) {
            c.drawText(PdfDesignPainter.fitShrink(String.format(Locale.US,
                    "Cubo: %.1f x %.1f x %.1f cm (ancho x alto x fondo, exterior) | Puerta %.1f x %.1f cm | Luz puerta-marco 1/8\" (0.32 cm)",
                    m.cubeData.W, m.cubeData.H, m.cubeData.D, m.cubeData.doorW, m.cubeData.doorH), dimP, drawRight - 46f, 6f),
                    42, 336, dimP);
        } else {
            c.drawText(String.format(Locale.US, "Dimensión: %.1f x %.1f cm (%s)",
                    m.widthCm, m.heightCm, m.isOuterMeasure ? "Exterior" : "Interior"), 42, 336, dimP);
        }
        if (m.clearSpacingCm > 0) {
            if (m.clearSpacingSecondCm > 0) {
                c.drawText(String.format(Locale.US, "Luz libre: %.1f cm (sent. 1) / %.1f cm (sent. 2)",
                        m.clearSpacingCm, m.clearSpacingSecondCm), 42, 348, dimP);
            } else {
                c.drawText(String.format(Locale.US, "Luz libre entre barrotes: %.1f cm", m.clearSpacingCm), 42, 348, dimP);
            }
        }

        // ---------------- Resumen de materiales ----------------
        float rightLeft = 350f;
        c.drawRect(rightLeft, drawTop, 578, drawBottom, border);
        float ry = 104f;
        c.drawText("RESUMEN DE MATERIALES", rightLeft + 8, ry, headerP);
        ry += 16f;
        ry = drawStockSummary(c, m.frameStockResult, m, rightLeft + 8, ry, headerP, bodyP, dimP, includePrices);
        if (m.infillStockResult != null) {
            ry += 8f;
            ry = drawStockSummary(c, m.infillStockResult, m, rightLeft + 8, ry, headerP, bodyP, dimP, includePrices);
        }

        boolean hasAlt = m.altStockResult != null;
        if (hasAlt) {
            // Material alterno (intercalado): resumen compacto para que todo quepa en el recuadro.
            ry += 4f;
            ry = drawAltStockSummary(c, m.altStockResult, m, rightLeft + 8, ry, bodyP, dimP, includePrices);
        }

        // Con muchos materiales extra (escalera con postes de union y pasamanos) cada uno va en un renglon.
        boolean compactExtras = m.extraStockResults.size() > 2;
        for (ProjectModel.StockResult xr : m.extraStockResults) {
            if (compactExtras) {
                ry += 2f;
                ry = drawCompactStock(c, xr, m, rightLeft + 8, ry, bodyP, includePrices);
            } else {
                ry += 4f;
                ry = drawAltStockSummary(c, xr, m, rightLeft + 8, ry, bodyP, dimP, includePrices);
            }
        }

        if (includePrices && (hasAlt || !m.extraStockResults.isEmpty())) {
            ry += 6f;
            c.drawLine(rightLeft + 6, ry, 572, ry, border);
            Paint small = new Paint(bodyP);
            small.setTextSize(7.8f);
            float wMax = 572f - (rightLeft + 8);
            ry += 11f;
            c.drawText(PdfDesignPainter.fitShrink("Tramos: " + LocalizationHelper.formatMoney(m.totalPurchaseCost, m)
                    + "  |  Consumibles: " + LocalizationHelper.formatMoney(m.consumablesCost, m), small, wMax, 5.5f),
                    rightLeft + 8, ry, small);
            ry += 10f;
            small.setTextSize(7.8f);
            c.drawText(PdfDesignPainter.fitShrink("Mano de obra: " + LocalizationHelper.formatMoney(m.laborCost, m)
                    + "  |  Pintura: " + LocalizationHelper.formatMoney(m.paintCost + m.paintColorsCost, m)
                    + (m.hardwareCost > 0.0 ? "  |  Aditamentos: " + LocalizationHelper.formatMoney(m.hardwareCost, m) : ""), small, wMax, 5.5f),
                    rightLeft + 8, ry, small);
            ry += 13f;
            c.drawText(PdfDesignPainter.fit("TOTAL SUGERIDO: " + LocalizationHelper.formatMoney(m.totalProjectQuote, m),
                    titleP, 572f - (rightLeft + 8)), rightLeft + 8, ry, titleP);
        } else if (includePrices) {
            ry += 8f;
            c.drawLine(rightLeft + 6, ry, 572, ry, border);
            ry += 13f;
            c.drawText("Costo tramos: " + LocalizationHelper.formatMoney(m.totalPurchaseCost, m), rightLeft + 8, ry, bodyP);
            ry += 12f;
            c.drawText("Consumibles: " + LocalizationHelper.formatMoney(m.consumablesCost, m), rightLeft + 8, ry, bodyP);
            ry += 12f;
            c.drawText("Mano de obra: " + LocalizationHelper.formatMoney(m.laborCost, m), rightLeft + 8, ry, bodyP);
            ry += 12f;
            c.drawText(PdfDesignPainter.fitShrink("Pintura: " + LocalizationHelper.formatMoney(m.paintCost + m.paintColorsCost, m)
                    + (m.paintSummary.isEmpty() ? "" : "  (" + m.paintSummary + ")"), bodyP, 572f - (rightLeft + 8), 5.0f), rightLeft + 8, ry, bodyP);
            if (m.hardwareCost > 0.0) {
                ry += 12f;
                c.drawText("Aditamentos (bisagras / chapa): " + LocalizationHelper.formatMoney(m.hardwareCost, m), rightLeft + 8, ry, bodyP);
            }
            ry += 15f;
            c.drawText(PdfDesignPainter.fit("TOTAL SUGERIDO: " + LocalizationHelper.formatMoney(m.totalProjectQuote, m),
                    titleP, 572f - (rightLeft + 8)), rightLeft + 8, ry, titleP);
        } else {
            ry += 14f;
            c.drawText("MODO HOJA DE TALLER (Sin precios)", rightLeft + 8, ry, dimP);
        }

        // ---------------- Lista de cortes agrupada por numero ----------------
        float tableTop = 366f;
        c.drawRect(34, tableTop, 578, 756, border);
        float ty = drawTableHeader(c, tableTop, headerP, border, false);

        Paint rowNumP = new Paint(Paint.ANTI_ALIAS_FLAG);
        rowNumP.setColor(Color.BLACK);
        rowNumP.setTextSize(9f);
        rowNumP.setFakeBoldText(true);

        int totalPieces = 0;
        for (ProjectModel.CutPiece cp : m.cutList) {
            totalPieces += cp.quantity;
            List<String> lines = angleLines(cp.cutAngles);
            float rowH = Math.max(13f, 10f * lines.size() + 3f);
            if (ty + rowH > 750f) {
                doc.finishPage(page);
                pageNo++;
                page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create());
                c = page.getCanvas();
                c.drawRect(24, 24, 588, 768, border);
                c.drawText(String.format(Locale.US, "%s — LISTA DE CORTES (continuación) — %s",
                        company.name.isEmpty() ? m.workshopName.toUpperCase(Locale.US) : company.name.toUpperCase(Locale.US),
                        m.projectName), 34, 44, headerP);
                c.drawRect(34, 56, 578, 756, border);
                ty = drawTableHeader(c, 56f, headerP, border, true);
            }
            ty = drawRow(c, cp, ty, rowNumP, bodyP, dimP, thin, rowH, lines);
        }
        if (ty + 14f < 752f) {
            c.drawText(String.format(Locale.US, "Total de piezas: %d   (los números son iguales cuando largo y cortes son iguales)", totalPieces),
                    42, ty + 6f, dimP);
        }

        doc.finishPage(page);

        if (m.shape.isHelical()) {
            // Escalera helicoidal: hoja aparte con la escalera completa (vista aerea, de lado, alturas y datos).
            pageNo++;
            page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create());
            HelicalOverview.drawPage(page.getCanvas(), m, String.format(Locale.US, "%s — VISTA GENERAL DE LA ESCALERA — %s",
                    company.name.isEmpty() ? m.workshopName.toUpperCase(Locale.US) : company.name.toUpperCase(Locale.US),
                    m.projectName));
            doc.finishPage(page);
        }
        if (m.shape.isStraightStair() && m.straightData != null) {
            // Escalera recta: hoja aparte con la escalera completa (de lado, planta, datos y trazo de los peldaños).
            pageNo++;
            page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create());
            String sTitle = String.format(Locale.US, "%s — ESCALERA COMPLETA — %s",
                    company.name.isEmpty() ? m.workshopName.toUpperCase(Locale.US) : company.name.toUpperCase(Locale.US),
                    m.projectName);
            List<String> more = StraightStairOverview.drawPage(page.getCanvas(), m, sTitle, true);
            doc.finishPage(page);
            if (!more.isEmpty()) {
                pageNo++;
                page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create());
                StraightStairOverview.drawMorePage(page.getCanvas(), m, sTitle, more);
                doc.finishPage(page);
            }
        }
        if (m.shape.isCube() && m.cubeData != null) {
            // Cubo: una hoja por cara (lateral, trasera y aerea), cada una con sus cotas.
            int[] faces = {CubeBox.FACE_SIDE, CubeBox.FACE_BACK, CubeBox.FACE_TOP};
            for (int f : faces) {
                pageNo++;
                page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create());
                drawCubeFacePage(page.getCanvas(), m, company, f, border, titleP, headerP, bodyP, dimP);
                doc.finishPage(page);
            }
        }
        return pageNo + 1;
    }

    /** Titulo de la cara del cubo en su hoja: "HOJA 2 · CARA 2 — CARA LATERAL (...)". */
    static String cubeFaceTitle(int face) {
        String sheet = face == CubeBox.FACE_TOP ? "HOJA 4" : String.format(Locale.US, "HOJA %d · CARA %d", face + 1, face + 1);
        return sheet + " — " + CubeBox.FACE_NAMES[face] + " " + CubeBox.FACE_NOTES[face];
    }

    /** Recuadro del dibujo de las hojas 2, 3 y 4 del cubo (lo usa tambien el editor de cotas). */
    static final float FACE_L = 34f, FACE_T = 88f, FACE_R = 578f, FACE_B = 640f;

    /** Cotas de una cara del cubo: las que dejo el usuario en el editor o las automaticas (con esa cara puesta). */
    static List<GapDimensions.Gap> cubeFaceGaps(ProjectModel m, int face) {
        List<GapDimensions.Gap> ed = face == CubeBox.FACE_SIDE ? m.pdfGapsSide
                : face == CubeBox.FACE_BACK ? m.pdfGapsBack
                : face == CubeBox.FACE_TOP ? m.pdfGapsTop : m.pdfGaps;
        return ed != null ? ed : GapDimensions.compute(m);
    }

    /** Cubo, hojas 2 a 4: cara lateral, trasera o aerea con sus cotas y los datos del cubo. */
    private static void drawCubeFacePage(Canvas c, ProjectModel m, CompanyProfile company, int face, Paint border,
                                         Paint titleP, Paint headerP, Paint bodyP, Paint dimP) {
        drawHeader(c, m, company, border, titleP, bodyP, dimP);
        c.drawRect(FACE_L, FACE_T, FACE_R, FACE_B, border);
        CubeBox.useFace(m, face);
        try {
            List<GapDimensions.Gap> gaps = cubeFaceGaps(m, face);
            float pad = designPad(m, gaps, FACE_L, FACE_T, FACE_R, FACE_B);
            float[] tf = PdfDesignPainter.drawDesign(c, m, FACE_L, FACE_T, FACE_R, FACE_B - 8f, pad, true);
            if (!gaps.isEmpty()) {
                PdfDesignPainter.drawGapDims(c, m, gaps, tf, FACE_L, FACE_T, FACE_R, FACE_B - 8f,
                        PdfDesignPainter.labelCircles(m, tf));
                Paint legend = new Paint(Paint.ANTI_ALIAS_FLAG);
                legend.setColor(Color.parseColor("#0E7490"));
                legend.setTextSize(6.5f);
                c.drawText("Cotas (cm)", FACE_L + 8f, FACE_T + 11f, legend);
            }
        } finally {
            CubeBox.useFace(m, CubeBox.FACE_FRONT);
        }
        Paint fp = new Paint(Paint.ANTI_ALIAS_FLAG);
        fp.setColor(Color.parseColor("#0F172A"));
        fp.setTextSize(9f);
        fp.setFakeBoldText(true);
        fp.setTextAlign(Paint.Align.RIGHT);
        c.drawText(cubeFaceTitle(face), FACE_R - 8f, FACE_T + 13f, fp);

        // Datos de la cara y del cubo.
        CubeBox.Data d = m.cubeData;
        float boxT = FACE_B + 8f;
        c.drawRect(FACE_L, boxT, FACE_R, 756f, border);
        float ry = boxT + 15f;
        c.drawText("DATOS DEL CUBO", FACE_L + 8f, ry, headerP);
        ry += 13f;
        Paint small = new Paint(bodyP);
        small.setTextSize(7.8f);
        float wMax = FACE_R - FACE_L - 16f;
        List<String> lines = new ArrayList<>();
        if (face == CubeBox.FACE_SIDE) {
            lines.add(String.format(Locale.US, "Cara lateral (lado derecho): %.1f x %.1f cm exterior, hueco %.1f x %.1f cm",
                    d.D, d.H, d.D - 2.0 * d.pd, d.openH));
            lines.add("El lado izquierdo es igual (visto desde la izquierda); los lados llevan el mismo diseño del interior");
        } else if (face == CubeBox.FACE_BACK) {
            lines.add(String.format(Locale.US, "Cara trasera: hueco %.1f x %.1f cm (entre postes y marcos)", d.openW, d.openH));
            lines.add("Lados, atrás y abajo llevan el mismo diseño del interior (estirado a cada pared)");
        } else {
            lines.add(String.format(Locale.US, "Cara aérea: marco de arriba %.1f x %.1f cm (ancho x fondo) con uniones a 45°",
                    d.W, d.D));
        }
        for (String line : d.info.split("\n")) {
            for (String part : line.split(" \\| ")) lines.add(part.trim());
        }
        for (String line : lines) {
            if (ry > 750f) break;
            c.drawText(PdfDesignPainter.fitShrink(line, small, wMax, 5.5f), FACE_L + 8f, ry, small);
            small.setTextSize(7.8f);
            ry += 10f;
        }
    }

    /** designPad para un recuadro cualquiera. */
    static float designPad(ProjectModel m, List<GapDimensions.Gap> gaps, float l, float t, float r, float b) {
        float pad = 18f;
        if (gaps != null && !gaps.isEmpty()) {
            float[] t0 = PdfDesignPainter.transform(m, l, t, r, b, 18f);
            if (PdfDesignPainter.gapsNeedOutside(gaps, t0[0])
                    || PdfDesignPainter.gapsBlocked(gaps, t0, PdfDesignPainter.labelCircles(m, t0))) {
                pad = Math.max(40f, PdfDesignPainter.outsidePad(gaps, t0[0]));
            }
        }
        return pad;
    }

    private static void drawHeader(Canvas c, ProjectModel m, CompanyProfile co, Paint border,
                                   Paint titleP, Paint bodyP, Paint dimP) {
        c.drawRect(24, 24, 588, 768, border);
        c.drawRect(24, 24, 588, 78, border);

        float textLeft = 34f;
        if (co.logo != null) {
            PdfDesignPainter.drawLogoFit(c, co.logo, 30f, 28f, 84f, 74f);
            textLeft = 92f;
        }

        // Bloque derecho: empresa, eslogan, telefono
        float rightEdge = 582f;
        float blockW = 0f;
        float ry = 38f;
        Paint nameP = new Paint(Paint.ANTI_ALIAS_FLAG);
        nameP.setColor(Color.BLACK);
        nameP.setTextSize(10.5f);
        nameP.setFakeBoldText(true);
        nameP.setTextAlign(Paint.Align.RIGHT);
        Paint sloganP = new Paint(Paint.ANTI_ALIAS_FLAG);
        sloganP.setColor(Color.DKGRAY);
        sloganP.setTextSize(8f);
        sloganP.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));
        sloganP.setTextAlign(Paint.Align.RIGHT);
        Paint phoneP = new Paint(Paint.ANTI_ALIAS_FLAG);
        phoneP.setColor(Color.DKGRAY);
        phoneP.setTextSize(8.5f);
        phoneP.setTextAlign(Paint.Align.RIGHT);

        final float maxBlock = 165f;
        if (!co.name.isEmpty()) {
            String t = PdfDesignPainter.fitShrink(co.name, nameP, maxBlock, 7f);
            c.drawText(t, rightEdge, ry, nameP);
            blockW = Math.max(blockW, nameP.measureText(t));
            ry += 12f;
        }
        if (!co.slogan.isEmpty()) {
            String t = PdfDesignPainter.fitShrink(co.slogan, sloganP, maxBlock, 6.5f);
            c.drawText(t, rightEdge, ry, sloganP);
            blockW = Math.max(blockW, sloganP.measureText(t));
            ry += 11f;
        }
        if (!co.phone.isEmpty()) {
            String t = PdfDesignPainter.fitShrink("Tel: " + co.phone, phoneP, maxBlock, 6.5f);
            c.drawText(t, rightEdge, ry, phoneP);
            blockW = Math.max(blockW, phoneP.measureText(t));
        }
        float blockLeft = (blockW > 0f) ? (rightEdge - blockW - 8f) : 584f;
        float maxTextW = Math.max(60f, blockLeft - textLeft);

        String title = co.name.isEmpty()
                ? m.workshopName.toUpperCase(Locale.US) + " — PLANO DE FABRICACIÓN"
                : "PLANO DE FABRICACIÓN";
        float origSize = titleP.getTextSize();
        String fittedTitle = PdfDesignPainter.fitShrink(title, titleP, maxTextW, 9f);
        c.drawText(fittedTitle, textLeft, 43, titleP);
        titleP.setTextSize(origSize);

        String dateStr = new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(new Date());
        String info = "Proyecto: " + m.projectName + "   |   Figura: " + m.shape.label + "   |   Fecha: " + dateStr;
        c.drawText(PdfDesignPainter.fit(info, bodyP, maxTextW), textLeft, 60, bodyP);
        c.drawText(PdfDesignPainter.fit(m.cornerAngleSummary == null ? "" : m.cornerAngleSummary, dimP, maxTextW),
                textLeft, 72, dimP);
    }

    private static float drawTableHeader(Canvas c, float tableTop, Paint headerP, Paint border, boolean continuation) {
        float ty = tableTop + 16f;
        c.drawText(continuation ? "LISTA DE CORTES (continuación)" : "LISTA DE CORTES Y ÁNGULOS (TRONZADORA)", 42, ty, headerP);
        ty += 15f;
        float orig = headerP.getTextSize();
        headerP.setTextSize(8.5f);
        c.drawText("Nº", COL_NUM, ty, headerP);
        c.drawText("Cant.", COL_QTY, ty, headerP);
        c.drawText("Grupo", COL_GROUP, ty, headerP);
        c.drawText("Perfil", COL_PROFILE, ty, headerP);
        c.drawText("Largo corte", COL_LEN, ty, headerP);
        c.drawText("Ángulos de corte (tubo / tronzadora)", COL_ANGLES, ty, headerP);
        headerP.setTextSize(orig);
        ty += 6f;
        c.drawLine(34, ty, 578, ty, border);
        return ty + 13f;
    }

    private static List<String> angleLines(String desc) {
        List<String> lines = new ArrayList<>();
        if (desc == null || desc.trim().isEmpty()) {
            lines.add("");
            return lines;
        }
        String[] parts = desc.split("\\s\\|\\s");
        if (parts.length <= 3) {
            for (String p : parts) lines.add(p.trim());
        } else {
            lines.add(parts[0].trim());
            lines.add(parts[1].trim());
            StringBuilder sb = new StringBuilder();
            for (int i = 2; i < parts.length; i++) {
                if (sb.length() > 0) sb.append(" | ");
                sb.append(parts[i].trim());
            }
            lines.add(sb.toString());
        }
        return lines;
    }

    private static float drawRow(Canvas c, ProjectModel.CutPiece cp, float y, Paint numP, Paint bodyP,
                                 Paint dimP, Paint thin, float rowH, List<String> lines) {
        c.drawText(cp.label == null || cp.label.isEmpty() ? "-" : cp.label, COL_NUM, y, numP);
        c.drawText(String.valueOf(cp.quantity), COL_QTY, y, bodyP);
        c.drawText(cp.group == null ? "" : cp.group, COL_GROUP, y, bodyP);
        c.drawText(PdfDesignPainter.fit(cp.profileName, bodyP, COL_LEN - COL_PROFILE - 6f), COL_PROFILE, y, bodyP);
        // Piezas que van sin medida (cadena, manivela): solo su cantidad.
        c.drawText(cp.lengthCm > 0.0 ? String.format(Locale.US, "%.2f cm", cp.lengthCm) : "—", COL_LEN, y, dimP);

        float maxW = COL_RIGHT - COL_ANGLES;
        float orig = bodyP.getTextSize();
        float ly = y;
        for (String line : lines) {
            bodyP.setTextSize(7.5f);
            c.drawText(PdfDesignPainter.fitShrink(line, bodyP, maxW, 6f), COL_ANGLES, ly, bodyP);
            ly += 10f;
        }
        bodyP.setTextSize(orig);
        float sepY = y + rowH - 9.5f;
        c.drawLine(34f, sepY, 578f, sepY, thin);
        return y + rowH;
    }

    /** Un renglon por material: rol, perfil, tramos a comprar y costo. */
    private static float drawCompactStock(Canvas c, ProjectModel.StockResult sr, ProjectModel m, float x, float y,
                                          Paint bodyP, boolean includePrices) {
        Paint small = new Paint(bodyP);
        small.setTextSize(7.4f);
        String t = String.format(Locale.US, "%s: %s · %d tramo(s) de %.2f m", sr.roleTitle, sr.profileDesc,
                sr.stockBarsNeeded, sr.stockLengthCm / 100.0);
        if (includePrices) t += " · " + LocalizationHelper.formatMoney(sr.purchaseCost, m);
        c.drawText(PdfDesignPainter.fitShrink(t, small, 572f - x, 5.0f), x, y, small);
        return y + 9f;
    }

    private static float drawAltStockSummary(Canvas c, ProjectModel.StockResult sr, ProjectModel m, float x, float y,
                                             Paint bodyP, Paint dimP, boolean includePrices) {
        final float maxW = 572f - x;
        Paint small = new Paint(bodyP);
        small.setTextSize(7.8f);
        Paint smallBold = new Paint(dimP);
        smallBold.setTextSize(7.8f);
        c.drawText(PdfDesignPainter.fitShrink(sr.roleTitle + ": " + sr.profileDesc, small, maxW, 5.5f), x, y, small);
        y += 10f;
        String buy = String.format(Locale.US, "Comprar: %d tramo(s) de %.2f m", sr.stockBarsNeeded, sr.stockLengthCm / 100.0);
        if (includePrices) buy += "  |  " + LocalizationHelper.formatMoney(sr.purchaseCost, m);
        c.drawText(PdfDesignPainter.fitShrink(buy, smallBold, maxW, 5.5f), x, y, smallBold);
        y += 10f;
        c.drawText(PdfDesignPainter.fitShrink(sr.leftoverText, small, maxW, 5.5f), x, y, small);
        return y + 10f;
    }

    private static float drawStockSummary(Canvas c, ProjectModel.StockResult sr, ProjectModel m, float x, float y,
                                          Paint headerP, Paint bodyP, Paint dimP, boolean includePrices) {
        final float maxW = 572f - x;
        c.drawText(PdfDesignPainter.fit(sr.roleTitle + ":", headerP, maxW), x, y, headerP);
        y += 12f;
        c.drawText(PdfDesignPainter.fit(sr.profileDesc, bodyP, maxW), x, y, bodyP);
        y += 12f;
        c.drawText(String.format(Locale.US, "Comprar: %d tramo(s) enteros de %.2f m", sr.stockBarsNeeded, sr.stockLengthCm / 100.0), x, y, dimP);
        y += 12f;
        Paint leftP = new Paint(bodyP);
        c.drawText(PdfDesignPainter.fitShrink(sr.leftoverText, leftP, maxW, 5.5f), x, y, leftP);
        if (includePrices) {
            y += 12f;
            c.drawText("Costo tramos: " + LocalizationHelper.formatMoney(sr.purchaseCost, m), x, y, bodyP);
        }
        y += 10f;
        return y;
    }
}
