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
import java.util.Date;
import java.util.Locale;

/**
 * PDF de Cliente. Solo lleva: imagen del proyecto, medidas totales, grosor del material y tipo de
 * material (mas el membrete de la empresa: logo, nombre, eslogan, telefono).
 * NO lleva costos, precios, cantidad de piezas, piezas a cortar ni lista de cortes.
 */
public class BasicPdfExporter {

    public static File exportBasic(Context context, ProjectModel m) throws Exception {
        CompanyProfile co = CompanyProfile.load(context);
        PdfDocument doc = new PdfDocument();
        writePages(doc, 1, co, m, false);
        return saveDoc(context, doc, "Diseno_ProyectoX_");
    }

    /** Guarda el documento en la carpeta de planos y lo cierra. */
    static File saveDoc(Context context, PdfDocument doc, String prefix) throws Exception {
        File dir = new File(context.getCacheDir(), "planos");
        if (!dir.exists()) dir.mkdirs();
        File outFile = new File(dir, prefix + System.currentTimeMillis() + ".pdf");
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            doc.writeTo(fos);
        }
        doc.close();
        return outFile;
    }

    /**
     * Escribe la(s) hoja(s) de cliente de un diseño a partir de la hoja pageNo y regresa el siguiente numero de hoja.
     * signature = true: lleva la leyenda de conformidad y los dos espacios de firma (PDF de cliente de un proyecto).
     */
    static int writePages(PdfDocument doc, int pageNo, CompanyProfile co, ProjectModel m, boolean signature) {
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(612, 792, pageNo).create());
        Canvas c = page.getCanvas();

        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setColor(Color.BLACK);
        border.setStrokeWidth(1.5f);

        Paint bold = new Paint(Paint.ANTI_ALIAS_FLAG);
        bold.setColor(Color.BLACK);
        bold.setFakeBoldText(true);

        Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
        body.setColor(Color.DKGRAY);
        body.setTextSize(9.5f);

        Paint blue = new Paint(Paint.ANTI_ALIAS_FLAG);
        blue.setColor(Color.parseColor("#0B5394"));
        blue.setFakeBoldText(true);

        // ---------------- Marco y membrete ----------------
        c.drawRect(24, 24, 588, 768, border);
        c.drawRect(24, 24, 588, 100, border);

        float textLeft = 34f;
        if (co.logo != null) {
            PdfDesignPainter.drawLogoFit(c, co.logo, 30f, 30f, 96f, 94f);
            textLeft = 106f;
        }

        String shownName = co.name.isEmpty() ? m.workshopName : co.name;
        float leftMax = 270f;
        bold.setTextSize(16f);
        c.drawText(PdfDesignPainter.fitShrink(shownName, bold, leftMax, 9f), textLeft, 52, bold);
        if (!co.slogan.isEmpty()) {
            Paint sl = new Paint(Paint.ANTI_ALIAS_FLAG);
            sl.setColor(Color.DKGRAY);
            sl.setTextSize(9.5f);
            sl.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));
            c.drawText(PdfDesignPainter.fitShrink(co.slogan, sl, leftMax, 6.5f), textLeft, 67, sl);
        }
        if (!co.phone.isEmpty()) {
            body.setTextSize(9.5f);
            c.drawText(PdfDesignPainter.fit("Tel: " + co.phone, body, leftMax), textLeft, 82, body);
        }

        Paint right = new Paint(Paint.ANTI_ALIAS_FLAG);
        right.setTextAlign(Paint.Align.RIGHT);
        right.setColor(Color.BLACK);
        right.setFakeBoldText(true);
        right.setTextSize(12f);
        c.drawText("DISEÑO DEL PROYECTO", 580, 48, right);
        right.setFakeBoldText(false);
        right.setColor(Color.DKGRAY);
        right.setTextSize(9f);
        c.drawText(PdfDesignPainter.fit("Proyecto: " + m.projectName, right, 270f), 580, 64, right);
        String dateStr = new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(new Date());
        c.drawText("Fecha: " + dateStr, 580, 78, right);

        // ---------------- Dibujo grande con cotas exteriores ----------------
        float boxL = 34f, boxT = 110f, boxR = 578f, boxB = signature ? 480f : 590f;
        c.drawRect(boxL, boxT, boxR, boxB, border);
        float[] tf = PdfDesignPainter.drawDesign(c, m, boxL, boxT, boxR, boxB, 56f, false);
        float sc = tf[0];
        float cx = tf[1];
        float cy = tf[2];

        double[] bb = PdfDesignPainter.outerBounds(m);
        double extW = bb[2] - bb[0];
        double extH = bb[3] - bb[1];
        float x0 = cx + (float) bb[0] * sc;
        float x1 = cx + (float) bb[2] * sc;
        float yTop = cy - (float) bb[3] * sc;
        float yBot = cy - (float) bb[1] * sc;

        Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
        dim.setColor(Color.parseColor("#B91C1C"));
        dim.setStyle(Paint.Style.STROKE);
        dim.setStrokeWidth(0.9f);
        Paint dimText = new Paint(Paint.ANTI_ALIAS_FLAG);
        dimText.setColor(Color.parseColor("#B91C1C"));
        dimText.setTextSize(11f);
        dimText.setFakeBoldText(true);
        dimText.setTextAlign(Paint.Align.CENTER);

        // Cota horizontal (ancho exterior), debajo del dibujo
        float yDim = yBot + 24f;
        c.drawLine(x0, yBot + 4f, x0, yDim + 5f, dim);
        c.drawLine(x1, yBot + 4f, x1, yDim + 5f, dim);
        c.drawLine(x0, yDim, x1, yDim, dim);
        arrowH(c, x0, yDim, 1f, dim);
        arrowH(c, x1, yDim, -1f, dim);
        c.drawText(lenText(extW), (x0 + x1) / 2f, yDim - 4f, dimText);

        // Cota vertical (alto exterior), a la derecha del dibujo
        float xDim = x1 + 24f;
        c.drawLine(x1 + 4f, yTop, xDim + 5f, yTop, dim);
        c.drawLine(x1 + 4f, yBot, xDim + 5f, yBot, dim);
        c.drawLine(xDim, yTop, xDim, yBot, dim);
        arrowV(c, xDim, yTop, 1f, dim);
        arrowV(c, xDim, yBot, -1f, dim);
        c.save();
        c.rotate(-90f, xDim + 12f, (yTop + yBot) / 2f);
        c.drawText(lenText(extH), xDim + 12f, (yTop + yBot) / 2f, dimText);
        c.restore();

        // ---------------- Cuadro de informacion: medidas, tipo y grosor del material ----------------
        float infoTop = signature ? 488f : 600f;
        c.drawRect(34f, infoTop, 578f, signature ? 628f : 748f, border);
        bold.setTextSize(12f);
        c.drawText("MEDIDAS TOTALES DEL DISEÑO", 44f, infoTop + 20f, bold);

        blue.setTextSize(13f);
        if (m.shape.isHelical()) {
            c.drawText("Diámetro: " + lenText(m.helDiamCm) + "     Altura: " + lenText(m.helSteps * m.helRiseCm)
                    + "     Peldaños: " + m.helSteps, 44f, infoTop + 40f, blue);
        } else {
            c.drawText("Ancho: " + lenText(extW) + "     Alto: " + lenText(extH), 44f, infoTop + 40f, blue);
        }

        body.setTextSize(9.5f);
        float iy = infoTop + 58f;
        if (!m.shape.isBoxShape() && !m.shape.isCustomPoly()) {
            double span = m.isOuterMeasure ? m.widthCm : (m.widthCm + 2.0 * m.frameFaceCm);
            c.drawText("Distancia exterior entre lados paralelos: " + lenText(span), 44f, iy, body);
            iy += 16f;
        } else if (m.shape == ProjectModel.ShapeType.STAIR_RAIL) {
            c.drawText(String.format(Locale.US, "Inclinación del pasamanos: %.0f°", m.stairTiltDeg), 44f, iy, body);
            iy += 16f;
        } else {
            iy += 4f;
        }

        // Dos columnas: tipo de material (izquierda) y grosor (derecha). Sin cantidades de piezas.
        boolean hasInfill = m.innerSegments != null && !m.innerSegments.isEmpty();
        final float colL = 44f;
        final float colR = 312f;
        final float colW = 250f;
        bold.setTextSize(10.5f);
        c.drawText("TIPO DE MATERIAL", colL, iy, bold);
        c.drawText("GROSOR DEL MATERIAL", colR, iy, bold);
        iy += 15f;
        c.drawText(PdfDesignPainter.fit("Marco: " + m.frameMaterialDesc, body, colW), colL, iy, body);
        c.drawText(PdfDesignPainter.fit("Marco: " + m.frameGauge, body, colW), colR, iy, body);
        iy += 14f;
        if (hasInfill) {
            c.drawText(PdfDesignPainter.fit("Relleno: " + m.infillMaterialDesc, body, colW), colL, iy, body);
            c.drawText(PdfDesignPainter.fit("Relleno: " + m.infillGauge, body, colW), colR, iy, body);
            if (m.altStockResult != null) {
                iy += 14f;
                c.drawText(PdfDesignPainter.fit("Alterno: " + m.altMaterialDesc, body, colW), colL, iy, body);
                c.drawText(PdfDesignPainter.fit("Alterno: " + m.altGauge, body, colW), colR, iy, body);
            }
            for (ProjectModel.StockResult xr : m.extraStockResults) {
                iy += 14f;
                c.drawText(PdfDesignPainter.fit("Otro: " + xr.profileDesc, body, 2 * colW), colL, iy, body);
            }
        } else {
            c.drawText("Relleno: sin relleno (solo marco)", colL, iy, body);
        }

        if (signature) drawConformity(c, co, m);

        // ---------------- Pie con datos de la empresa ----------------
        if (co.hasText()) {
            StringBuilder foot = new StringBuilder();
            if (!co.name.isEmpty()) foot.append(co.name);
            if (!co.slogan.isEmpty()) foot.append(foot.length() > 0 ? "  ·  " : "").append(co.slogan);
            if (!co.phone.isEmpty()) foot.append(foot.length() > 0 ? "  ·  " : "").append("Tel: ").append(co.phone);
            Paint fp = new Paint(Paint.ANTI_ALIAS_FLAG);
            fp.setColor(Color.GRAY);
            fp.setTextSize(8.5f);
            fp.setTextAlign(Paint.Align.CENTER);
            c.drawText(PdfDesignPainter.fitShrink(foot.toString(), fp, 540f, 6f), 306f, 761f, fp);
        }

        doc.finishPage(page);
        int next = pageNo + 1;

        if (m.shape.isHelical()) {
            // Escalera helicoidal: segunda hoja con la escalera completa (vista aerea, de lado y alturas).
            PdfDocument.Page page2 = doc.startPage(new PdfDocument.PageInfo.Builder(612, 792, next).create());
            HelicalOverview.drawPage(page2.getCanvas(), m, "ESCALERA COMPLETA — " + m.projectName);
            doc.finishPage(page2);
            next++;
        }
        return next;
    }

    /** Leyenda de conformidad del cliente y dos espacios de firma lado a lado (cliente y contratista / empresa). */
    private static void drawConformity(Canvas c, CompanyProfile co, ProjectModel m) {
        Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
        head.setColor(Color.BLACK);
        head.setFakeBoldText(true);
        head.setTextSize(9.5f);
        Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        txt.setColor(Color.DKGRAY);
        txt.setTextSize(8.3f);
        float y = 642f;
        c.drawText("CONFORMIDAD Y AUTORIZACIÓN DEL DISEÑO", 44f, y, head);
        String legend = "El presente diseño, con las medidas, materiales y características aquí indicadas, corresponde al "
                + "producto final autorizado. Con su firma, el cliente manifiesta que lo revisó, que está de acuerdo con él "
                + "y que autoriza su fabricación e instalación tal como se muestra. Cualquier cambio posterior deberá "
                + "solicitarse y acordarse por escrito entre ambas partes, y podrá modificar el costo y el tiempo de entrega.";
        y += 12f;
        for (String line : wrap(legend, txt, 524f)) {
            c.drawText(line, 44f, y, txt);
            y += 10.5f;
        }

        Paint ln = new Paint(Paint.ANTI_ALIAS_FLAG);
        ln.setColor(Color.BLACK);
        ln.setStyle(Paint.Style.STROKE);
        ln.setStrokeWidth(0.8f);
        Paint lab = new Paint(Paint.ANTI_ALIAS_FLAG);
        lab.setColor(Color.BLACK);
        lab.setFakeBoldText(true);
        lab.setTextSize(8.5f);
        lab.setTextAlign(Paint.Align.CENTER);
        Paint sm = new Paint(Paint.ANTI_ALIAS_FLAG);
        sm.setColor(Color.GRAY);
        sm.setTextSize(7.2f);
        sm.setTextAlign(Paint.Align.CENTER);
        float lineY = 730f;
        c.drawLine(60f, lineY, 280f, lineY, ln);
        c.drawLine(332f, lineY, 552f, lineY, ln);
        c.drawText("ACEPTACIÓN DEL CLIENTE", 170f, lineY + 10f, lab);
        c.drawText("CONTRATISTA / EMPRESA", 442f, lineY + 10f, lab);
        c.drawText("Nombre, firma y fecha", 170f, lineY + 19f, sm);
        String emp = co.name.isEmpty() ? m.workshopName : co.name;
        c.drawText(PdfDesignPainter.fit(emp + " · Nombre, firma y fecha", sm, 220f), 442f, lineY + 19f, sm);
    }

    /** Parte un texto en renglones que quepan en maxW. */
    private static java.util.List<String> wrap(String text, Paint p, float maxW) {
        java.util.List<String> out = new java.util.ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String w : text.split(" ")) {
            String cand = line.length() == 0 ? w : line + " " + w;
            if (p.measureText(cand) > maxW && line.length() > 0) {
                out.add(line.toString());
                line = new StringBuilder(w);
            } else {
                line = new StringBuilder(cand);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    private static String lenText(double cm) {
        return String.format(Locale.US, "%.1f cm (%.2f in)", cm, cm / 2.54);
    }

    private static void arrowH(Canvas c, float x, float y, float dir, Paint p) {
        c.drawLine(x, y, x + dir * 6f, y - 2.5f, p);
        c.drawLine(x, y, x + dir * 6f, y + 2.5f, p);
    }

    private static void arrowV(Canvas c, float x, float y, float dir, Paint p) {
        c.drawLine(x, y, x - 2.5f, y + dir * 6f, p);
        c.drawLine(x, y, x + 2.5f, y + dir * 6f, p);
    }
}


