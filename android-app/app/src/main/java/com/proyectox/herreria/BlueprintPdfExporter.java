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
                pad = 40f;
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
            c.drawText("CARA DELANTERA (puerta) · hoja 1", drawRight - 6f, anyAltPiece ? 108 : 99, face);
        }

        if (m.shape.isHelical()) {
            c.drawText(PdfDesignPainter.fit(String.format(Locale.US, "Un peldaño de %d | Ancho mayor %.1f cm | Ø %.0f cm | Sube %.1f cm",
                    m.helSteps, m.helTreadWideCm, m.helDiamCm, m.helRiseCm), dimP, drawRight - 50f), 42, 336, dimP);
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
        if (m.shape.isCube() && m.cubeData != null) {
            // Cubo: hoja aparte con la cara trasera (con sus cotas) y la vista desde arriba (parrilla, si lleva).
            pageNo++;
            page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create());
            drawCubeBackPage(page.getCanvas(), m, company, border, titleP, headerP, bodyP, dimP);
            doc.finishPage(page);
        }
        return pageNo + 1;
    }

    /** Cubo, hoja 2: cara trasera (vista desde atras) con sus cotas, datos y vista desde arriba. */
    private static void drawCubeBackPage(Canvas c, ProjectModel m, CompanyProfile company, Paint border, Paint titleP,
                                         Paint headerP, Paint bodyP, Paint dimP) {
        drawHeader(c, m, company, border, titleP, bodyP, dimP);
        float drawLeft = 34f, drawTop = 88f, drawRight = 340f, drawBottom = 355f;
        c.drawRect(drawLeft, drawTop, drawRight, drawBottom, border);
        CubeBox.useFace(m, 1);
        try {
            List<GapDimensions.Gap> gaps = (m.pdfGapsBack != null) ? m.pdfGapsBack : GapDimensions.compute(m);
            float pad = designPad(m, gaps);
            float[] tf = PdfDesignPainter.drawDesign(c, m, drawLeft, drawTop, drawRight, 326f, pad, true);
            if (!gaps.isEmpty()) {
                PdfDesignPainter.drawGapDims(c, m, gaps, tf, drawLeft, drawTop, drawRight, 326f,
                        PdfDesignPainter.labelCircles(m, tf));
                Paint legend = new Paint(Paint.ANTI_ALIAS_FLAG);
                legend.setColor(Color.parseColor("#0E7490"));
                legend.setTextSize(6.5f);
                c.drawText("Cotas entre postes (cm)", 42, 99, legend);
            }
        } finally {
            CubeBox.useFace(m, 0);
        }
        Paint face = new Paint(Paint.ANTI_ALIAS_FLAG);
        face.setColor(Color.parseColor("#0F172A"));
        face.setTextSize(7f);
        face.setFakeBoldText(true);
        face.setTextAlign(Paint.Align.RIGHT);
        c.drawText("CARA TRASERA (vista desde atrás) · hoja 2", drawRight - 6f, 99, face);
        CubeBox.Data d = m.cubeData;
        c.drawText(PdfDesignPainter.fitShrink(String.format(Locale.US, "Hueco de la cara trasera: %.1f x %.1f cm (entre postes y marcos)",
                d.openW, d.openH), dimP, drawRight - 46f, 6f), 42, 336, dimP);
        c.drawText(PdfDesignPainter.fitShrink("Lados, atrás y abajo llevan el mismo diseño del interior (estirado a cada pared)",
                bodyP, drawRight - 46f, 6f), 42, 348, bodyP);

        // Datos a la derecha.
        float rightLeft = 350f;
        c.drawRect(rightLeft, drawTop, 578, drawBottom, border);
        float ry = 104f;
        c.drawText("DATOS DEL CUBO", rightLeft + 8, ry, headerP);
        ry += 15f;
        Paint small = new Paint(bodyP);
        small.setTextSize(7.8f);
        float wMax = 572f - (rightLeft + 8);
        for (String line : d.info.split("\n")) {
            for (String part : line.split(" \\| ")) {
                if (ry > drawBottom - 8f) break;
                c.drawText(PdfDesignPainter.fitShrink(part.trim(), small, wMax, 5.5f), rightLeft + 8, ry, small);
                small.setTextSize(7.8f);
                ry += 10f;
            }
        }

        // Vista desde arriba (planta): marco de arriba y, si lleva, la parrilla con sus guias, PTR, barra y cadenas.
        float tTop = 366f;
        c.drawRect(34, tTop, 578, 756, border);
        c.drawText(d.grill != null ? "VISTA DESDE ARRIBA: PARRILLA ELEVADIZA" : "VISTA DESDE ARRIBA", 42, tTop + 16f, headerP);
        drawCubeTopView(c, m, 44f, tTop + 26f, 568f, 742f, bodyP, dimP,
                m.pdfTopDims != null ? m.pdfTopDims : CubeBox.defaultTopDims(), null);
    }

    /** Planta del cubo (frente abajo): marco de arriba, PTR de 1", guias en C, parrilla, varillas, barra y cadenas. */
    /** Recuadro de la vista desde arriba en la hoja 2 del cubo (lo usa tambien el editor de cotas). */
    static final float TOP_L = 44f, TOP_T = 392f, TOP_R = 568f, TOP_B = 742f;

    /**
     * Planta del cubo (frente abajo) con sus cotas exteriores: dims = lados con cota (0 = ancho arriba, 1 = ancho abajo,
     * 2 = fondo a la izquierda, 3 = fondo a la derecha). marks (opcional) recibe {indice, x, y} del centro de cada cota.
     */
    static void drawCubeTopView(Canvas c, ProjectModel m, float l, float t, float r, float b, Paint bodyP, Paint dimP,
                                List<Integer> dims, List<float[]> marks) {
        CubeBox.Data d = m.cubeData;
        CubeBox.Grill g = d.grill;
        double hw = d.W / 2.0;
        double hd = d.D / 2.0;
        double minX = -hw;
        double maxX = hw;
        if (g != null) {
            minX = Math.min(minX, g.barX0);
            maxX = Math.max(maxX, g.barX1 + CubeBox.CRANK_HANDLE_CM);
        }
        float pad = 44f;
        float k = (float) Math.min((r - l - 2 * pad) / (maxX - minX), (b - t - 2 * pad) / (2.0 * hd));
        float ox = (l + r) / 2f - (float) ((minX + maxX) / 2.0) * k;
        float oz = (t + b) / 2f;
        Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
        frame.setColor(Color.parseColor("#CBD5E1"));
        Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
        white.setColor(Color.WHITE);
        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setColor(Color.parseColor("#334155"));
        stroke.setStrokeWidth(0.9f);
        Paint dark = new Paint(Paint.ANTI_ALIAS_FLAG);
        dark.setColor(Color.parseColor("#64748B"));
        Paint steel = new Paint(Paint.ANTI_ALIAS_FLAG);
        steel.setColor(Color.parseColor("#94A3B8"));
        // Marco de arriba (anillo) con sus ingletes.
        c.drawRect(ox + (float) -hw * k, oz + (float) -hd * k, ox + (float) hw * k, oz + (float) hd * k, frame);
        c.drawRect(ox + (float) (-hw + d.fd) * k, oz + (float) (-hd + d.fd) * k, ox + (float) (hw - d.fd) * k,
                oz + (float) (hd - d.fd) * k, white);
        c.drawRect(ox + (float) -hw * k, oz + (float) -hd * k, ox + (float) hw * k, oz + (float) hd * k, stroke);
        c.drawRect(ox + (float) (-hw + d.fd) * k, oz + (float) (-hd + d.fd) * k, ox + (float) (hw - d.fd) * k,
                oz + (float) (hd - d.fd) * k, stroke);
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                c.drawLine(ox + (float) (sx * hw) * k, oz + (float) (sz * hd) * k,
                        ox + (float) (sx * (hw - d.fd)) * k, oz + (float) (sz * (hd - d.fd)) * k, stroke);
            }
        }
        Paint lbl = new Paint(dimP);
        lbl.setTextAlign(Paint.Align.CENTER);
        lbl.setTextSize(8f);
        c.drawText("FRENTE (puerta)", ox, oz + (float) hd * k + 12f, lbl);
        c.drawText("ATRÁS", ox, oz - (float) hd * k - 5f, lbl);
        // Cotas exteriores del marco visto desde arriba (ancho y fondo), afuera de todo el dibujo.
        if (dims != null) {
            Paint dl = new Paint(Paint.ANTI_ALIAS_FLAG);
            dl.setColor(Color.parseColor("#0E7490"));
            dl.setStyle(Paint.Style.STROKE);
            dl.setStrokeWidth(0.7f);
            Paint ext = new Paint(dl);
            ext.setStrokeWidth(0.5f);
            ext.setPathEffect(new android.graphics.DashPathEffect(new float[]{2.5f, 2f}, 0f));
            Paint dt = new Paint(Paint.ANTI_ALIAS_FLAG);
            dt.setColor(Color.parseColor("#0E7490"));
            dt.setTextSize(8f);
            dt.setFakeBoldText(true);
            dt.setTextAlign(Paint.Align.CENTER);
            float fx0 = ox + (float) -hw * k, fx1 = ox + (float) hw * k;
            float fz0 = oz + (float) -hd * k, fz1 = oz + (float) hd * k;
            float ax0 = ox + (float) minX * k, ax1 = ox + (float) maxX * k;
            for (int i = 0; i < dims.size(); i++) {
                int side = dims.get(i);
                float mx;
                float my;
                if (side == 0 || side == 1) {
                    float y = side == 0 ? fz0 - 22f : fz1 + 24f;
                    float ye = side == 0 ? fz0 - 2f : fz1 + 2f;
                    c.drawLine(fx0, ye, fx0, y + (side == 0 ? -3f : 3f), ext);
                    c.drawLine(fx1, ye, fx1, y + (side == 0 ? -3f : 3f), ext);
                    topArrowLine(c, fx0, y, fx1, y, dl);
                    mx = (fx0 + fx1) / 2f;
                    my = y;
                    c.drawText(String.format(Locale.US, "%.1f", d.W), mx, y - 3f, dt);
                } else {
                    float x = side == 2 ? ax0 - 22f : ax1 + 22f;
                    float xe = side == 2 ? fx0 - 2f : fx1 + 2f;
                    c.drawLine(xe, fz0, x + (side == 2 ? -3f : 3f), fz0, ext);
                    c.drawLine(xe, fz1, x + (side == 2 ? -3f : 3f), fz1, ext);
                    topArrowLine(c, x, fz0, x, fz1, dl);
                    mx = x;
                    my = (fz0 + fz1) / 2f;
                    c.save();
                    c.rotate(-90f, x - 4f, my);
                    c.drawText(String.format(Locale.US, "%.1f", d.D), x - 4f, my, dt);
                    c.restore();
                }
                if (marks != null) marks.add(new float[]{i, mx, my});
            }
        }
        if (g == null) return;
        // Parrilla: marco de 1/2" y varillas de 1/4" de lado a lado.
        float gx0 = ox + (float) (-g.gw / 2.0) * k;
        float gx1 = ox + (float) (g.gw / 2.0) * k;
        float gz0 = oz + (float) (-g.gd / 2.0) * k;
        float gz1 = oz + (float) (g.gd / 2.0) * k;
        float fk = (float) CubeBox.GRILL_FRAME_CM * k;
        c.drawRect(gx0, gz0, gx1, gz1, steel);
        c.drawRect(gx0 + fk, gz0 + fk, gx1 - fk, gz1 - fk, white);
        c.drawRect(gx0, gz0, gx1, gz1, stroke);
        c.drawRect(gx0 + fk, gz0 + fk, gx1 - fk, gz1 - fk, stroke);
        Paint rod = new Paint(Paint.ANTI_ALIAS_FLAG);
        rod.setColor(Color.parseColor("#B45309"));
        rod.setStrokeWidth(Math.max(0.6f, (float) CubeBox.GRILL_ROD_CM * k));
        double gdIn = g.gd - 2.0 * CubeBox.GRILL_FRAME_CM;
        for (int i = 0; i < g.bars; i++) {
            double zc = -gdIn / 2.0 + g.barGap * (i + 1) + CubeBox.GRILL_ROD_CM * (i + 0.5);
            float zz = oz + (float) zc * k;
            c.drawLine(gx0 + fk, zz, gx1 - fk, zz, rod);
        }
        // Cadenas (vistas desde arriba: de la barra a las dos esquinas de cada lado).
        Paint ch = new Paint(Paint.ANTI_ALIAS_FLAG);
        ch.setColor(Color.parseColor("#475569"));
        ch.setStrokeWidth(0.8f);
        ch.setPathEffect(new android.graphics.DashPathEffect(new float[]{2f, 1.5f}, 0f));
        for (double[][] cc : g.chains) {
            c.drawLine(ox + (float) cc[0][0] * k, oz + (float) cc[0][2] * k, ox + (float) cc[1][0] * k,
                    oz + (float) cc[1][2] * k, ch);
        }
        // Barra larga (al centro del fondo; atraviesa la punta de los PTR) con la manivela del lado derecho.
        float br = Math.max(0.8f, (float) (CubeBox.GRILL_BAR_D_CM / 2.0) * k);
        c.drawRect(ox + (float) g.barX0 * k, oz - br, ox + (float) (g.barX1 + CubeBox.CRANK_HANDLE_CM) * k, oz + br, dark);
        c.drawRect(ox + (float) g.barX0 * k, oz - br, ox + (float) (g.barX1 + CubeBox.CRANK_HANDLE_CM) * k, oz + br, stroke);
        // PTR de 1" y guias en C (espalda pegada a la parrilla, alas abrazando el PTR, abierta hacia afuera).
        double tC = CubeBox.GUIDE_T_CM;
        double gz = CubeBox.GUIDE_W_CM / 2.0;
        for (int s = -1; s <= 1; s += 2) {
            double a0 = s * g.postIn;
            double a1 = s * g.postOut;
            c.drawRect(ox + (float) Math.min(a0, a1) * k, oz + (float) (-CubeBox.GRILL_POST_CM / 2.0) * k,
                    ox + (float) Math.max(a0, a1) * k, oz + (float) (CubeBox.GRILL_POST_CM / 2.0) * k, dark);
            double xb = s * g.guideBack;
            double xt = s * g.guideTip;
            double xbi = xb + s * tC;
            float[][] rs = {
                    {(float) Math.min(xb, xbi), (float) -gz, (float) Math.max(xb, xbi), (float) gz},
                    {(float) Math.min(xb, xt), (float) (gz - tC), (float) Math.max(xb, xt), (float) gz},
                    {(float) Math.min(xb, xt), (float) -gz, (float) Math.max(xb, xt), (float) (-gz + tC)}};
            for (float[] q : rs) {
                c.drawRect(ox + q[0] * k, oz + q[1] * k, ox + q[2] * k, oz + q[3] * k, steel);
                c.drawRect(ox + q[0] * k, oz + q[1] * k, ox + q[2] * k, oz + q[3] * k, stroke);
            }
        }
        Paint note = new Paint(bodyP);
        note.setTextSize(7.5f);
        note.setTextAlign(Paint.Align.LEFT);
        float ny = b - 4f;
        c.drawText(PdfDesignPainter.fitShrink(String.format(Locale.US,
                "Parrilla %.1f x %.1f cm (por dentro de la cara interna del marco) · %d varillas de 1/4\" (luz %.1f cm) · "
                        + "a %.1f cm sobre el cubo · PTR de 1\" de %.1f cm · guías en C de 1 1/4\" de 10 cm",
                g.gw, g.gd, g.bars, g.barGap, g.height, g.postLen), note, r - l, 5f), l, ny, note);
    }

    /** Linea de cota con puntas de flecha (vista desde arriba del cubo). */
    private static void topArrowLine(Canvas c, float ax, float ay, float bx, float by, Paint p) {
        c.drawLine(ax, ay, bx, by, p);
        float len = (float) Math.hypot(bx - ax, by - ay);
        if (len < 1f) return;
        float ux = (bx - ax) / len, uy = (by - ay) / len;
        float px = -uy, py = ux;
        c.drawLine(ax, ay, ax + ux * 4.2f + px * 1.8f, ay + uy * 4.2f + py * 1.8f, p);
        c.drawLine(ax, ay, ax + ux * 4.2f - px * 1.8f, ay + uy * 4.2f - py * 1.8f, p);
        c.drawLine(bx, by, bx - ux * 4.2f + px * 1.8f, by - uy * 4.2f + py * 1.8f, p);
        c.drawLine(bx, by, bx - ux * 4.2f - px * 1.8f, by - uy * 4.2f - py * 1.8f, p);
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
