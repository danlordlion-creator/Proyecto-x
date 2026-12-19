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
        int next = writePages(doc, 1, co, m, false);
        writeChangesPage(doc, next, co, m.projectName, m.workshopName);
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
        double[] bb = drawDesignWithDims(c, m, boxL, boxT, boxR, boxB);
        double extW = bb[2] - bb[0];
        double extH = bb[3] - bb[1];
        if (m.shape.isCube()) {
            Paint fl = new Paint(Paint.ANTI_ALIAS_FLAG);
            fl.setColor(Color.parseColor("#0F172A"));
            fl.setTextSize(9f);
            fl.setFakeBoldText(true);
            c.drawText(BlueprintPdfExporter.cubeFaceTitle(CubeBox.FACE_FRONT), boxL + 8f, boxT + 14f, fl);
        }

        // ---------------- Cuadro de informacion: medidas, tipo y grosor del material ----------------
        float infoTop = signature ? 488f : 600f;
        c.drawRect(34f, infoTop, 578f, signature ? 628f : 748f, border);
        bold.setTextSize(12f);
        c.drawText("MEDIDAS TOTALES DEL DISEÑO", 44f, infoTop + 20f, bold);

        blue.setTextSize(13f);
        if (m.shape.isHelical()) {
            c.drawText("Diámetro: " + lenText(m.helDiamCm) + "     Altura: " + lenText(m.helSteps * m.helRiseCm)
                    + "     Peldaños: " + m.helSteps, 44f, infoTop + 40f, blue);
        } else if (m.shape.isStraightStair() && m.straightData != null) {
            StraightStair.Data sd = m.straightData;
            c.drawText("Altura: " + lenText(sd.H) + "     Largo: " + lenText(sd.run) + "     Ancho: " + lenText(sd.W)
                    + "     Peldaños: " + sd.n, 44f, infoTop + 40f, blue);
        } else if (m.shape.isCube() && m.cubeData != null) {
            c.drawText("Ancho: " + lenText(m.cubeData.W) + "     Alto: " + lenText(m.cubeData.H)
                    + "     Fondo: " + lenText(m.cubeData.D), 44f, infoTop + 40f, blue);
        } else {
            c.drawText("Ancho: " + lenText(extW) + "     Alto: " + lenText(extH), 44f, infoTop + 40f, blue);
        }

        body.setTextSize(9.5f);
        float iy = infoTop + 58f;
        if (!m.shape.isBoxShape() && !m.shape.isCustomPoly() && !m.shape.isCube()) {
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
            if (m.extraStockResults.size() > 2) {
                // Muchos materiales (escalera con postes de union y pasamanos): dos por renglon.
                Paint sm = new Paint(body);
                sm.setTextSize(8.5f);
                for (int xi = 0; xi < m.extraStockResults.size(); xi += 2) {
                    iy += 12f;
                    ProjectModel.StockResult a = m.extraStockResults.get(xi);
                    c.drawText(PdfDesignPainter.fitShrink(a.roleTitle + ": " + a.profileDesc, sm, colW + 10f, 6f), colL, iy, sm);
                    if (xi + 1 < m.extraStockResults.size()) {
                        ProjectModel.StockResult b2 = m.extraStockResults.get(xi + 1);
                        c.drawText(PdfDesignPainter.fitShrink(b2.roleTitle + ": " + b2.profileDesc, sm, colW, 6f), colR, iy, sm);
                    }
                }
            } else {
                for (ProjectModel.StockResult xr : m.extraStockResults) {
                    iy += 14f;
                    c.drawText(PdfDesignPainter.fit("Otro: " + xr.profileDesc, body, 2 * colW), colL, iy, body);
                }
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
        if (m.shape.isStraightStair() && m.straightData != null) {
            // Escalera recta: la escalera completa, solo con las medidas de afuera.
            PdfDocument.Page page2 = doc.startPage(new PdfDocument.PageInfo.Builder(612, 792, next).create());
            StraightStairOverview.drawPage(page2.getCanvas(), m, "ESCALERA COMPLETA — " + m.projectName, false);
            doc.finishPage(page2);
            next++;
        }
        if (m.shape.isCube() && m.cubeData != null) {
            next = writeCubeFacePage(doc, next, co, m, CubeBox.FACE_SIDE);
            next = writeCubeFacePage(doc, next, co, m, CubeBox.FACE_BACK);
            next = writeCubeFacePage(doc, next, co, m, CubeBox.FACE_TOP);
        }
        return next;
    }

    /** Dibujo grande con las cotas exteriores (ancho abajo y alto a la derecha). Regresa la caja exterior (cm). */
    private static double[] drawDesignWithDims(Canvas c, ProjectModel m, float boxL, float boxT, float boxR, float boxB) {
        float[] tf = PdfDesignPainter.drawDesign(c, m, boxL, boxT, boxR, boxB, 56f, false);
        float sc = tf[0];
        float cx = tf[1];
        float cy = tf[2];

        // Medidas del cuerpo (sin la parrilla del cubo); la altura total con la parrilla va aparte, a la izquierda.
        double[] all = PdfDesignPainter.outerBounds(m);
        double[] bb = PdfDesignPainter.outerBoundsBody(m);
        double extW = bb[2] - bb[0];
        double extH = bb[3] - bb[1];
        float x0 = cx + (float) bb[0] * sc;
        float x1 = cx + (float) bb[2] * sc;
        float yTop = cy - (float) bb[3] * sc;
        float yBot = cy - (float) bb[1] * sc;
        float xAllR = cx + (float) all[2] * sc;
        float xAllL = cx + (float) all[0] * sc;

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
        // Debajo de todo (con patas, la cota del ancho va abajo de las patas).
        float yLow = Math.max(yBot, cy - (float) all[1] * sc);
        float yDim = yLow + 24f;
        c.drawLine(x0, yLow + 4f, x0, yDim + 5f, dim);
        c.drawLine(x1, yLow + 4f, x1, yDim + 5f, dim);
        c.drawLine(x0, yDim, x1, yDim, dim);
        arrowH(c, x0, yDim, 1f, dim);
        arrowH(c, x1, yDim, -1f, dim);
        c.drawText(lenText(extW), (x0 + x1) / 2f, yDim - 4f, dimText);

        // Cota vertical (alto exterior), a la derecha del dibujo
        float xDim = Math.max(x1, xAllR) + 24f;
        c.drawLine(x1 + 4f, yTop, xDim + 5f, yTop, dim);
        c.drawLine(x1 + 4f, yBot, xDim + 5f, yBot, dim);
        c.drawLine(xDim, yTop, xDim, yBot, dim);
        arrowV(c, xDim, yTop, 1f, dim);
        arrowV(c, xDim, yBot, -1f, dim);
        c.save();
        c.rotate(-90f, xDim + 12f, (yTop + yBot) / 2f);
        c.drawText(lenText(extH), xDim + 12f, (yTop + yBot) / 2f, dimText);
        c.restore();

        if (all[3] - bb[3] > 0.5 || bb[1] - all[1] > 0.5) {
            // Altura total con las patas y / o la parrilla (del piso a la punta de los PTR), a la izquierda.
            float yAllTop = cy - (float) all[3] * sc;
            float yAllBot = cy - (float) Math.min(all[1], bb[1]) * sc;
            float xl = Math.min(x0, xAllL) - 24f;
            c.drawLine(Math.min(x0, xAllL) - 4f, yAllTop, xl - 5f, yAllTop, dim);
            c.drawLine(x0 - 4f, yAllBot, xl - 5f, yAllBot, dim);
            c.drawLine(xl, yAllTop, xl, yAllBot, dim);
            arrowV(c, xl, yAllTop, 1f, dim);
            arrowV(c, xl, yAllBot, -1f, dim);
            c.save();
            c.rotate(-90f, xl - 6f, (yAllTop + yAllBot) / 2f);
            c.drawText(lenText(all[3] - Math.min(all[1], bb[1])), xl - 6f, (yAllTop + yAllBot) / 2f, dimText);
            c.restore();
        }
        return bb;
    }

    /** Cubo: hoja de una cara (lateral, trasera o aerea) con sus medidas exteriores (con patas, si lleva). */
    private static int writeCubeFacePage(PdfDocument doc, int pageNo, CompanyProfile co, ProjectModel m, int face) {
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(612, 792, pageNo).create());
        Canvas c = page.getCanvas();
        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setColor(Color.BLACK);
        border.setStrokeWidth(1.5f);
        c.drawRect(24, 24, 588, 768, border);
        Paint bold = new Paint(Paint.ANTI_ALIAS_FLAG);
        bold.setColor(Color.BLACK);
        bold.setFakeBoldText(true);
        bold.setTextSize(13f);
        String shownName = co.name.isEmpty() ? m.workshopName : co.name;
        c.drawText(PdfDesignPainter.fitShrink(shownName + " — " + m.projectName, bold, 540f, 8f), 34, 48, bold);
        Paint fl = new Paint(Paint.ANTI_ALIAS_FLAG);
        fl.setColor(Color.parseColor("#0F172A"));
        fl.setTextSize(10f);
        fl.setFakeBoldText(true);
        c.drawText(PdfDesignPainter.fitShrink(BlueprintPdfExporter.cubeFaceTitle(face), fl, 540f, 7f), 34, 66, fl);
        float boxL = 34f, boxT = 80f, boxR = 578f, boxB = 640f;
        c.drawRect(boxL, boxT, boxR, boxB, border);
        CubeBox.useFace(m, face);
        try {
            drawDesignWithDims(c, m, boxL, boxT, boxR, boxB);
        } finally {
            CubeBox.useFace(m, CubeBox.FACE_FRONT);
        }
        CubeBox.Data d = m.cubeData;
        Paint blue = new Paint(Paint.ANTI_ALIAS_FLAG);
        blue.setColor(Color.parseColor("#0B5394"));
        blue.setFakeBoldText(true);
        blue.setTextSize(12f);
        String sizes = "Ancho: " + lenText(d.W) + "     Alto: " + lenText(d.H) + "     Fondo: " + lenText(d.D);
        if (d.leg > 0.0) sizes += "     Alto con patas: " + lenText(d.H + d.leg);
        c.drawText(PdfDesignPainter.fitShrink(sizes, blue, 530f, 8f), 44f, 664f, blue);
        Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
        body.setColor(Color.DKGRAY);
        body.setTextSize(9.5f);
        float y = 682f;
        if (face != CubeBox.FACE_TOP) {
            c.drawText(PdfDesignPainter.fit("Los lados, la parte de atrás y la de abajo llevan el mismo diseño del interior.",
                    body, 530f), 44f, y, body);
            y += 16f;
        }
        if (d.grill != null) {
            CubeBox.Grill g = d.grill;
            c.drawText(PdfDesignPainter.fitShrink(String.format(Locale.US,
                    "Parrilla elevadiza con manivela: %s x %s, %d varillas, a %s sobre el cubo.",
                    lenText(g.gw), lenText(g.gd), g.bars, lenText(g.height)), body, 530f, 6f), 44f, y, body);
        }
        doc.finishPage(page);
        return pageNo + 1;
    }

    /**
     * Hoja final del PDF de cliente, para llenar A MANO en taller, planta u obra:
     *  1) Modificaciones al diseño original (cambio de material, de medida o cualquier otra alteracion), en renglones.
     *  2) Firma del herrero / encargado que hizo los cambios.
     *  3) Conformidad de entrega: lo plasmado en este PDF (diseño + modificaciones anotadas) es el proyecto que se
     *     entrega, con la firma del cliente.
     * Regresa el siguiente numero de hoja.
     */
    static int writeChangesPage(PdfDocument doc, int pageNo, CompanyProfile co, String projectName, String workshopName) {
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(612, 792, pageNo).create());
        Canvas c = page.getCanvas();

        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setColor(Color.BLACK);
        border.setStrokeWidth(1.5f);
        Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        grid.setStyle(Paint.Style.STROKE);
        grid.setColor(Color.parseColor("#94A3B8"));
        grid.setStrokeWidth(0.6f);
        Paint ln = new Paint(Paint.ANTI_ALIAS_FLAG);
        ln.setStyle(Paint.Style.STROKE);
        ln.setColor(Color.BLACK);
        ln.setStrokeWidth(0.8f);
        Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
        head.setColor(Color.BLACK);
        head.setFakeBoldText(true);
        head.setTextSize(10.5f);
        Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        txt.setColor(Color.DKGRAY);
        txt.setTextSize(8.3f);
        Paint colP = new Paint(Paint.ANTI_ALIAS_FLAG);
        colP.setColor(Color.BLACK);
        colP.setFakeBoldText(true);
        colP.setTextSize(7.8f);
        colP.setTextAlign(Paint.Align.CENTER);
        Paint lab = new Paint(Paint.ANTI_ALIAS_FLAG);
        lab.setColor(Color.BLACK);
        lab.setFakeBoldText(true);
        lab.setTextSize(8.5f);
        lab.setTextAlign(Paint.Align.CENTER);
        Paint sm = new Paint(Paint.ANTI_ALIAS_FLAG);
        sm.setColor(Color.GRAY);
        sm.setTextSize(7.2f);
        sm.setTextAlign(Paint.Align.CENTER);

        // ---------------- Marco y membrete (igual que las otras hojas de cliente) ----------------
        c.drawRect(24, 24, 588, 768, border);
        c.drawRect(24, 24, 588, 100, border);
        float textLeft = 34f;
        if (co.logo != null) {
            PdfDesignPainter.drawLogoFit(c, co.logo, 30f, 30f, 96f, 94f);
            textLeft = 106f;
        }
        Paint bold = new Paint(Paint.ANTI_ALIAS_FLAG);
        bold.setColor(Color.BLACK);
        bold.setFakeBoldText(true);
        bold.setTextSize(16f);
        String shownName = co.name.isEmpty() ? workshopName : co.name;
        c.drawText(PdfDesignPainter.fitShrink(shownName, bold, 250f, 9f), textLeft, 52, bold);
        if (!co.slogan.isEmpty()) {
            Paint sl = new Paint(Paint.ANTI_ALIAS_FLAG);
            sl.setColor(Color.DKGRAY);
            sl.setTextSize(9.5f);
            sl.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));
            c.drawText(PdfDesignPainter.fitShrink(co.slogan, sl, 250f, 6.5f), textLeft, 67, sl);
        }
        if (!co.phone.isEmpty()) {
            Paint ph = new Paint(Paint.ANTI_ALIAS_FLAG);
            ph.setColor(Color.DKGRAY);
            ph.setTextSize(9.5f);
            c.drawText(PdfDesignPainter.fit("Tel: " + co.phone, ph, 250f), textLeft, 82, ph);
        }
        Paint right = new Paint(Paint.ANTI_ALIAS_FLAG);
        right.setTextAlign(Paint.Align.RIGHT);
        right.setColor(Color.BLACK);
        right.setFakeBoldText(true);
        right.setTextSize(11.5f);
        c.drawText("MODIFICACIONES Y ENTREGA", 580, 48, right);
        right.setFakeBoldText(false);
        right.setColor(Color.DKGRAY);
        right.setTextSize(9f);
        c.drawText(PdfDesignPainter.fit("Proyecto: " + projectName, right, 260f), 580, 64, right);
        c.drawText("Hoja para llenar a mano en taller / obra", 580, 78, right);

        // ---------------- 1) Modificaciones al diseño original ----------------
        // Alturas: lo que sobra de la hoja es para los renglones de modificaciones.
        final float h2 = 86f;
        final float h3 = 120f;
        float top = 110f;
        float boxB = 756f - h3 - 8f - h2 - 8f;
        c.drawRect(34f, top, 578f, boxB, border);
        float y = top + 16f;
        c.drawText("1. MODIFICACIONES EN TALLER, PLANTA U OBRA", 44f, y, head);
        y += 13f;
        String help = "Anote a mano todo cambio al diseño original que se haga al fabricar o al instalar: un material que se "
                + "cambió por otro, una medida distinta, piezas de más o de menos, otro acabado o cualquier otra alteración. "
                + "Si no hubo ningún cambio, marque la casilla \"Sin modificaciones\".";
        for (String line : wrap(help, txt, 524f)) {
            c.drawText(line, 44f, y, txt);
            y += 10.5f;
        }
        y += 4f;
        c.drawRect(44f, y - 8f, 53f, y + 1f, ln);
        Paint chk = new Paint(txt);
        chk.setColor(Color.BLACK);
        chk.setFakeBoldText(true);
        c.drawText("Sin modificaciones", 58f, y, chk);
        y += 10f;

        // Tabla de renglones vacios para escribir con pluma.
        final float[] cols = {44f, 66f, 168f, 290f, 412f, 568f};
        final String[] heads = {"Nº", "Pieza o zona", "Decía el diseño", "Se cambió a", "Motivo / observaciones"};
        float tTop = y;
        float headH = 15f;
        float rowH = 21f;
        int rows = (int) Math.floor((boxB - 10f - (tTop + headH)) / rowH);
        float tBot = tTop + headH + rows * rowH;
        Paint headFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        headFill.setColor(Color.parseColor("#E2E8F0"));
        headFill.setStyle(Paint.Style.FILL);
        c.drawRect(cols[0], tTop, cols[cols.length - 1], tTop + headH, headFill);
        for (int i = 0; i < heads.length; i++) {
            c.drawText(PdfDesignPainter.fitShrink(heads[i], colP, cols[i + 1] - cols[i] - 4f, 5.5f),
                    (cols[i] + cols[i + 1]) / 2f, tTop + 10.5f, colP);
            colP.setTextSize(7.8f);
        }
        Paint numP = new Paint(sm);
        numP.setColor(Color.DKGRAY);
        for (int r = 0; r <= rows; r++) {
            float ry = tTop + headH + r * rowH;
            c.drawLine(cols[0], ry, cols[cols.length - 1], ry, grid);
            if (r < rows) c.drawText(String.valueOf(r + 1), (cols[0] + cols[1]) / 2f, ry + 13.5f, numP);
        }
        for (float cx : cols) c.drawLine(cx, tTop, cx, tBot, grid);
        c.drawRect(cols[0], tTop, cols[cols.length - 1], tBot, ln);

        // ---------------- 2) Firma del herrero / encargado ----------------
        float t2 = boxB + 8f;
        float b2 = t2 + h2;
        c.drawRect(34f, t2, 578f, b2, border);
        y = t2 + 16f;
        c.drawText("2. RESPONSABLE DE LOS CAMBIOS (HERRERO / ENCARGADO DE LA OBRA)", 44f, y, head);
        y += 12f;
        c.drawText(PdfDesignPainter.fit("Confirmo que las modificaciones anotadas arriba son las que se hicieron al fabricar o instalar este proyecto.",
                txt, 524f), 44f, y, txt);
        float sigY = b2 - 22f;
        c.drawLine(60f, sigY, 300f, sigY, ln);
        c.drawLine(332f, sigY, 552f, sigY, ln);
        c.drawText("NOMBRE Y FIRMA DEL HERRERO / ENCARGADO", 180f, sigY + 10f, lab);
        c.drawText("FECHA", 442f, sigY + 10f, lab);

        // ---------------- 3) Conformidad de entrega y firma del cliente ----------------
        float t3 = b2 + 8f;
        float b3 = 756f;
        c.drawRect(34f, t3, 578f, b3, border);
        y = t3 + 16f;
        c.drawText("3. CONFORMIDAD Y RECEPCIÓN DEL CLIENTE", 44f, y, head);
        y += 13f;
        String legend = "El cliente declara que lo plasmado en este documento —el diseño de las hojas anteriores junto con "
                + "las modificaciones anotadas en esta hoja— es el proyecto que se le entrega. Manifiesta que lo revisó y que "
                + "lo recibe completo, conforme y a su entera satisfacción. Cualquier cambio que no esté anotado en esta hoja "
                + "no forma parte de lo acordado ni de lo entregado.";
        for (String line : wrap(legend, txt, 524f)) {
            c.drawText(line, 44f, y, txt);
            y += 10.5f;
        }
        float cY = b3 - 26f;
        c.drawLine(60f, cY, 300f, cY, ln);
        c.drawLine(332f, cY, 552f, cY, ln);
        c.drawText("NOMBRE Y FIRMA DEL CLIENTE", 180f, cY + 10f, lab);
        c.drawText("FECHA DE ENTREGA", 442f, cY + 10f, lab);
        c.drawText("Recibí de conformidad", 180f, cY + 19f, sm);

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
            c.drawText(PdfDesignPainter.fitShrink(foot.toString(), fp, 540f, 6f), 306f, 764f, fp);
        }

        doc.finishPage(page);
        return pageNo + 1;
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
