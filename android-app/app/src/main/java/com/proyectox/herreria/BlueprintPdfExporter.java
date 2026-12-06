package com.proyectox.herreria;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class BlueprintPdfExporter {

    public static File exportBlueprint(Context context, ProjectModel m, boolean includePrices) throws Exception {
        PdfDocument doc = new PdfDocument();
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(612, 792, 1).create();
        PdfDocument.Page page = doc.startPage(pageInfo);
        Canvas c = page.getCanvas();

        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setColor(Color.BLACK);
        border.setStrokeWidth(1.5f);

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

        c.drawRect(24, 24, 588, 768, border);
        c.drawRect(24, 24, 588, 78, border);
        c.drawText(m.workshopName.toUpperCase(Locale.US) + " — PLANO DE FABRICACIÓN", 34, 43, titleP);
        String dateStr = new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(new Date());
        c.drawText("Proyecto: " + m.projectName + "   |   Figura: " + m.shape.label + "   |   Fecha: " + dateStr, 34, 60, bodyP);
        c.drawText(m.cornerAngleSummary, 34, 72, dimP);

        float drawLeft = 34f, drawTop = 88f, drawRight = 340f, drawBottom = 355f;
        c.drawRect(drawLeft, drawTop, drawRight, drawBottom, border);

        double maxDim = Math.max(m.widthCm, m.heightCm);
        if (maxDim <= 0) maxDim = 100.0;
        float sc = (float) (200.0 / maxDim);
        float cx = (drawLeft + drawRight) / 2f;
        float cy = (drawTop + drawBottom) / 2f - 6f;

        Paint frameDraw = new Paint(Paint.ANTI_ALIAS_FLAG);
        frameDraw.setColor(Color.parseColor("#334155"));
        frameDraw.setStyle(Paint.Style.STROKE);

        Paint infillDraw = new Paint(Paint.ANTI_ALIAS_FLAG);
        infillDraw.setColor(Color.parseColor("#B45309"));
        infillDraw.setStyle(Paint.Style.STROKE);

        infillDraw.setStrokeWidth(Math.max(2f, (float) (m.infillFaceCm * sc)));
        for (ProjectModel.CutPiece seg : m.innerSegments) {
            c.drawLine(
                    (float) (cx + seg.x1 * sc), (float) (cy + seg.y1 * sc),
                    (float) (cx + seg.x2 * sc), (float) (cy + seg.y2 * sc),
                    infillDraw
            );
        }

        frameDraw.setStrokeWidth(Math.max(3f, (float) (m.frameFaceCm * sc)));
        for (ProjectModel.CutPiece seg : m.outerSegments) {
            c.drawLine(
                    (float) (cx + seg.x1 * sc), (float) (cy + seg.y1 * sc),
                    (float) (cx + seg.x2 * sc), (float) (cy + seg.y2 * sc),
                    frameDraw
            );
        }

        c.drawText(String.format(Locale.US, "Dimensión: %.1f x %.1f cm (%s)",
                m.widthCm, m.heightCm, m.isOuterMeasure ? "Exterior" : "Interior"), 42, 336, dimP);
        if (m.clearSpacingCm > 0) {
            c.drawText(String.format(Locale.US, "Luz libre entre barrotes: %.1f cm", m.clearSpacingCm), 42, 348, dimP);
        }

        float rightLeft = 350f;
        c.drawRect(rightLeft, drawTop, 578, drawBottom, border);
        float ry = 104f;
        c.drawText("RESUMEN DE MATERIALES", rightLeft + 8, ry, headerP);
        ry += 16f;
        ry = drawStockSummary(c, m.frameStockResult, rightLeft + 8, ry, headerP, bodyP, dimP, includePrices);
        if (m.infillStockResult != null) {
            ry += 8f;
            ry = drawStockSummary(c, m.infillStockResult, rightLeft + 8, ry, headerP, bodyP, dimP, includePrices);
        }

        if (includePrices) {
            ry += 10f;
            c.drawLine(rightLeft + 6, ry, 572, ry, border);
            ry += 14f;
            c.drawText(String.format(Locale.US, "Costo Tramos: $%.2f MXN", m.totalPurchaseCost), rightLeft + 8, ry, bodyP);
            ry += 13f;
            c.drawText(String.format(Locale.US, "Consumibles: $%.2f MXN", m.consumablesCost), rightLeft + 8, ry, bodyP);
            ry += 13f;
            c.drawText(String.format(Locale.US, "Mano de Obra: $%.2f MXN", m.laborCost), rightLeft + 8, ry, bodyP);
            ry += 16f;
            c.drawText(String.format(Locale.US, "TOTAL SUGERIDO: $%.2f MXN", m.totalProjectQuote), rightLeft + 8, ry, titleP);
        } else {
            ry += 14f;
            c.drawText("MODO HOJA DE TALLER (Sin precios)", rightLeft + 8, ry, dimP);
        }

        float tableTop = 366f;
        c.drawRect(34, tableTop, 578, 756, border);
        float ty = tableTop + 16f;
        c.drawText("LISTA DE CORTES Y ÁNGULOS (TRONZADORA)", 42, ty, headerP);
        ty += 15f;
        c.drawText("Cant. | Grupo     | Perfil              | Largo Corte | Ángulos de Corte", 42, ty, headerP);
        ty += 6f;
        c.drawLine(34, ty, 578, ty, border);
        ty += 13f;

        for (ProjectModel.CutPiece cp : m.cutList) {
            if (ty > 744f) break;
            String line = String.format(Locale.US, "%-5d | %-9s | %-19s | %7.2f cm  | %s",
                    cp.quantity,
                    cp.group,
                    cp.profileName.length() > 19 ? cp.profileName.substring(0, 19) : cp.profileName,
                    cp.lengthCm,
                    cp.cutAngles);
            c.drawText(line, 42, ty, bodyP);
            ty += 13f;
        }

        doc.finishPage(page);

        File dir = new File(context.getCacheDir(), "planos");
        if (!dir.exists()) dir.mkdirs();
        File outFile = new File(dir, "Plano_ProyectoX_" + System.currentTimeMillis() + ".pdf");
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            doc.writeTo(fos);
        }
        doc.close();
        return outFile;
    }

    private static float drawStockSummary(Canvas c, ProjectModel.StockResult sr, float x, float y,
                                          Paint headerP, Paint bodyP, Paint dimP, boolean includePrices) {
        c.drawText(sr.roleTitle + ":", x, y, headerP);
        y += 12f;
        c.drawText(sr.profileDesc, x, y, bodyP);
        y += 12f;
        c.drawText(String.format(Locale.US, "Comprar: %d tramo(s) de %.2f m", sr.stockBarsNeeded, sr.stockLengthCm / 100.0), x, y, dimP);
        y += 12f;
        c.drawText(String.format(Locale.US, "Sobrante útil: %.1f cm | Merma: %.1f cm", sr.usableScrapCm, sr.wasteScrapCm), x, y, bodyP);
        if (includePrices) {
            y += 12f;
            c.drawText(String.format(Locale.US, "Costo tramos: $%.2f MXN", sr.purchaseCost), x, y, bodyP);
        }
        y += 10f;
        return y;
    }
}
