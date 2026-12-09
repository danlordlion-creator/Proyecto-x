package com.proyectox.herreria;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.pdf.PdfDocument;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class BlueprintPdfExporter {

    private static final int PAGE_W = 612;
    private static final int PAGE_H = 792;

    // ---------------------------------------------------------------- estilos

    private static class Styles {
        final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint thin = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint title = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint header = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint dimLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint dimExt = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint arrow = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint labelPost = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint labelFrame = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint frameFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint frameStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint angledFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint postFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint infillStroke = new Paint(Paint.ANTI_ALIAS_FLAG);

        Styles() {
            border.setStyle(Paint.Style.STROKE);
            border.setColor(Color.BLACK);
            border.setStrokeWidth(1.5f);

            thin.setStyle(Paint.Style.STROKE);
            thin.setColor(Color.parseColor("#94A3B8"));
            thin.setStrokeWidth(0.5f);

            title.setColor(Color.BLACK);
            title.setTextSize(14f);
            title.setFakeBoldText(true);

            header.setColor(Color.BLACK);
            header.setTextSize(10f);
            header.setFakeBoldText(true);

            body.setColor(Color.DKGRAY);
            body.setTextSize(8.5f);

            small.setColor(Color.DKGRAY);
            small.setTextSize(7.2f);

            dim.setColor(Color.parseColor("#0B5394"));
            dim.setTextSize(8.5f);
            dim.setFakeBoldText(true);

            dimLine.setStyle(Paint.Style.STROKE);
            dimLine.setColor(Color.parseColor("#0B5394"));
            dimLine.setStrokeWidth(0.6f);

            dimExt.setStyle(Paint.Style.STROKE);
            dimExt.setColor(Color.parseColor("#64748B"));
            dimExt.setStrokeWidth(0.4f);

            arrow.setStyle(Paint.Style.FILL);
            arrow.setColor(Color.parseColor("#0B5394"));

            halo.setStyle(Paint.Style.FILL);
            halo.setColor(Color.argb(225, 255, 255, 255));

            labelPost.setColor(Color.BLACK);
            labelPost.setTextSize(7f);
            labelPost.setFakeBoldText(true);

            labelFrame.setColor(Color.parseColor("#7F1D1D"));
            labelFrame.setTextSize(6.5f);
            labelFrame.setFakeBoldText(true);

            frameFill.setColor(Color.parseColor("#CBD5E1"));
            frameFill.setStyle(Paint.Style.FILL);

            frameStroke.setColor(Color.parseColor("#334155"));
            frameStroke.setStyle(Paint.Style.STROKE);
            frameStroke.setStrokeWidth(1.0f);
            frameStroke.setStrokeJoin(Paint.Join.MITER);

            angledFill.setColor(Color.parseColor("#F59E0B"));
            angledFill.setStyle(Paint.Style.FILL);

            postFill.setColor(Color.parseColor("#FBBF24"));
            postFill.setStyle(Paint.Style.FILL);

            infillStroke.setColor(Color.parseColor("#92400E"));
            infillStroke.setStyle(Paint.Style.STROKE);
            infillStroke.setStrokeJoin(Paint.Join.MITER);
            infillStroke.setStrokeWidth(0.8f);
        }
    }

    private static class Xf {
        float sc, cx, cy;
        double ox, oy;

        float x(double v) {
            return (float) (cx + (v - ox) * sc);
        }

        float y(double v) {
            return (float) (cy - (v - oy) * sc);
        }
    }

    // ---------------------------------------------------------------- PDF 1: taller / cotización

    public static File exportBlueprint(Context context, ProjectModel m, boolean includePrices) throws Exception {
        Styles st = new Styles();
        PdfDocument doc = new PdfDocument();
        int pageNo = 1;

        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create());
        Canvas c = page.getCanvas();

        drawTitleBlock(c, m, st, "PLANO DE FABRICACIÓN");

        float boxL = 34f, boxT = 88f, boxR = 578f, boxB = 500f;
        c.drawRect(boxL, boxT, boxR, boxB, st.border);

        double[] ob = bbox(outerPoly(m));
        double bw = Math.max(1.0, ob[2] - ob[0]);
        double bh = Math.max(1.0, ob[3] - ob[1]);
        float mL = 64f, mR = 64f, mT = 48f, mB = 66f;
        float availW = (boxR - boxL) - mL - mR;
        float availH = (boxB - boxT) - mT - mB;
        Xf xf = new Xf();
        xf.sc = (float) Math.min(availW / bw, availH / bh);
        xf.cx = boxL + mL + availW / 2f;
        xf.cy = boxT + mT + availH / 2f;
        xf.ox = (ob[0] + ob[2]) / 2.0;
        xf.oy = (ob[1] + ob[3]) / 2.0;

        drawProject(c, m, xf, st, true);
        drawWorkshopDimensions(c, m, xf, st, ob);

        c.drawText("Cotas en cm. Donde hay luces iguales se acota UNA por grupo (xN = cantidad de espacios iguales).",
                boxL + 6, boxB - 6, st.small);

        // ---- Resumen y notas
        float sumTop = 508f;
        c.drawRect(34, sumTop, 306, 756, st.border);
        c.drawRect(312, sumTop, 578, 756, st.border);

        float ry = sumTop + 14f;
        c.drawText("RESUMEN DE MATERIALES", 42, ry, st.header);
        ry += 14f;
        ry = drawStockSummary(c, m.frameStockResult, 42, ry, st.header, st.body, st.dim, includePrices);
        if (m.infillStockResult != null) {
            ry += 6f;
            drawStockSummary(c, m.infillStockResult, 42, ry, st.header, st.body, st.dim, includePrices);
        }

        float ny = sumTop + 14f;
        c.drawText("DATOS DEL PROYECTO", 320, ny, st.header);
        ny += 13f;
        c.drawText(String.format(Locale.US, "Dimensión: %.1f x %.1f cm (%s)",
                m.widthCm, m.heightCm, m.isOuterMeasure ? "Exterior" : "Interior"), 320, ny, st.dim);
        ny += 12f;
        c.drawText(String.format(Locale.US, "Abertura interior: %.1f x %.1f cm", m.innerWidthCm, m.innerHeightCm), 320, ny, st.body);
        ny += 12f;
        if (m.clearSpacingCm > 0) {
            c.drawText(String.format(Locale.US, "Luz libre entre barrotes: %.1f cm", m.clearSpacingCm), 320, ny, st.dim);
            ny += 12f;
        }
        c.drawText("Piezas totales: " + m.pieces.size() + " (ver hojas 2+ para cada pieza)", 320, ny, st.body);
        ny += 14f;
        c.drawText("Numeración:  M = marco   |   número solo = poste", 320, ny, st.small);
        ny += 9f;
        c.drawText("Mismo número = piezas idénticas (largo y cortes iguales).", 320, ny, st.small);
        ny += 9f;
        c.drawText("Si el corte va en sentido contrario, lleva otro número.", 320, ny, st.small);
        ny += 14f;

        if (includePrices) {
            c.drawLine(318, ny, 572, ny, st.border);
            ny += 14f;
            c.drawText(String.format(Locale.US, "Costo Tramos: $%.2f MXN", m.totalPurchaseCost), 320, ny, st.body);
            ny += 13f;
            c.drawText(String.format(Locale.US, "Consumibles: $%.2f MXN", m.consumablesCost), 320, ny, st.body);
            ny += 13f;
            c.drawText(String.format(Locale.US, "Mano de Obra: $%.2f MXN", m.laborCost), 320, ny, st.body);
            ny += 16f;
            c.drawText(String.format(Locale.US, "TOTAL SUGERIDO: $%.2f MXN", m.totalProjectQuote), 320, ny, st.title);
        } else {
            c.drawText("MODO HOJA DE TALLER (Sin precios)", 320, ny, st.dim);
        }
        drawFooter(c, st, pageNo);
        doc.finishPage(page);

        // ---- Lista de cortes detallada (pieza por pieza)
        pageNo++;
        page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create());
        c = page.getCanvas();
        float ty = startListPage(c, m, st);

        for (ProjectModel.PieceDetail d : m.pieces) {
            if (ty > 736f) {
                drawFooter(c, st, pageNo);
                doc.finishPage(page);
                pageNo++;
                page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create());
                c = page.getCanvas();
                ty = startListPage(c, m, st);
            }
            String head = String.format(Locale.US, "%s %d  (pieza %d de %d)   |   Largo de corte: %.2f cm   |   Ubic. centro: x=%.1f  y=%.1f cm",
                    "Marco".equals(d.group) ? "Marco" : "Poste", d.number, d.seqInNumber, d.totalInNumber,
                    d.lengthCm, d.posXFromCornerCm, d.posYFromCornerCm);
            Paint hp = st.header;
            hp.setTextSize(8.2f);
            c.drawText(head, 40, ty, hp);
            hp.setTextSize(10f);
            ty += 10f;
            String prof = d.profileName.length() > 28 ? d.profileName.substring(0, 28) : d.profileName;
            c.drawText(d.endADesc + "     " + d.endBDesc, 48, ty, st.small);
            ty += 8.5f;
            c.drawText("Perfil: " + prof + "     (en el dibujo: " + labelText(d) + ")", 48, ty, st.small);
            ty += 5f;
            c.drawLine(40, ty, 572, ty, st.thin);
            ty += 9f;
        }
        if (m.pieces.isEmpty()) {
            c.drawText("Sin detalle de piezas disponible.", 40, ty, st.body);
        }
        drawFooter(c, st, pageNo);
        doc.finishPage(page);

        return write(context, doc, "Plano_Taller_");
    }

    private static float startListPage(Canvas c, ProjectModel m, Styles st) {
        c.drawRect(24, 24, 588, 768, st.border);
        c.drawText(m.workshopName.toUpperCase(Locale.US) + " — LISTA DE CORTES POR PIEZA", 34, 43, st.title);
        c.drawText("Cada pieza va por separado y con el número que tiene en el dibujo. A = extremo inferior/izq., B = extremo superior/der.",
                34, 56, st.small);
        c.drawLine(24, 64, 588, 64, st.border);
        return 80f;
    }

    private static String labelText(ProjectModel.PieceDetail d) {
        return "Marco".equals(d.group) ? d.label : String.valueOf(d.number);
    }

    private static void drawFooter(Canvas c, Styles st, int pageNo) {
        c.drawText("Hoja " + pageNo, 540, 762, st.small);
    }

    // ---------------------------------------------------------------- PDF 2: cliente

    public static File exportClient(Context context, ProjectModel m) throws Exception {
        Styles st = new Styles();
        PdfDocument doc = new PdfDocument();
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create());
        Canvas c = page.getCanvas();

        drawTitleBlock(c, m, st, "PROYECTO");

        float boxL = 34f, boxT = 88f, boxR = 578f, boxB = 520f;
        c.drawRect(boxL, boxT, boxR, boxB, st.border);

        double[] ob = bbox(outerPoly(m));
        double bw = Math.max(1.0, ob[2] - ob[0]);
        double bh = Math.max(1.0, ob[3] - ob[1]);
        float mL = 64f, mR = 40f, mT = 34f, mB = 62f;
        float availW = (boxR - boxL) - mL - mR;
        float availH = (boxB - boxT) - mT - mB;
        Xf xf = new Xf();
        xf.sc = (float) Math.min(availW / bw, availH / bh);
        xf.cx = boxL + mL + availW / 2f;
        xf.cy = boxT + mT + availH / 2f;
        xf.ox = (ob[0] + ob[2]) / 2.0;
        xf.oy = (ob[1] + ob[3]) / 2.0;

        drawProject(c, m, xf, st, false);

        float left = xf.x(ob[0]);
        float right = xf.x(ob[2]);
        float top = xf.y(ob[3]);
        float bottom = xf.y(ob[1]);
        dimHoriz(c, left, right, bottom + 24f, bottom, bottom,
                String.format(Locale.US, "%.1f cm", ob[2] - ob[0]), st);
        dimVert(c, top, bottom, left - 24f, left, left,
                String.format(Locale.US, "%.1f cm", ob[3] - ob[1]), st);

        float by = boxB + 22f;
        c.drawRect(34, boxB + 8, 578, 756, st.border);
        c.drawText("DATOS DEL PROYECTO", 44, by, st.header);
        by += 20f;
        c.drawText("Medidas", 44, by, st.header);
        by += 13f;
        c.drawText(String.format(Locale.US, "Ancho: %.1f cm   |   Alto: %.1f cm   (%s)",
                m.widthCm, m.heightCm, m.isOuterMeasure ? "medida exterior" : "medida interior"), 54, by, st.body);
        by += 11f;
        c.drawText(String.format(Locale.US, "Abertura libre interior: %.1f x %.1f cm", m.innerWidthCm, m.innerHeightCm), 54, by, st.body);
        by += 20f;
        c.drawText("Tipo de material", 44, by, st.header);
        by += 13f;
        c.drawText("Marco: " + m.frameProfileName, 54, by, st.body);
        by += 11f;
        if (m.infillType != ProjectModel.InfillType.NONE && !m.innerSegments.isEmpty()) {
            c.drawText("Relleno: " + m.infillProfileName, 54, by, st.body);
            by += 11f;
        }
        by += 9f;
        c.drawText("Grosor del material", 44, by, st.header);
        by += 13f;
        c.drawText("Marco: " + m.frameGauge + String.format(Locale.US, "  (sección %.2f x %.2f cm)",
                m.frameSideAIn * 2.54, m.frameSideBIn * 2.54), 54, by, st.body);
        by += 11f;
        if (m.infillType != ProjectModel.InfillType.NONE && !m.innerSegments.isEmpty()) {
            c.drawText("Relleno: " + m.infillGauge + String.format(Locale.US, "  (sección %.2f x %.2f cm)",
                    m.infillSideAIn * 2.54, m.infillSideBIn * 2.54), 54, by, st.body);
        }

        doc.finishPage(page);
        return write(context, doc, "Proyecto_Cliente_");
    }

    // ---------------------------------------------------------------- bloques comunes

    private static void drawTitleBlock(Canvas c, ProjectModel m, Styles st, String subtitle) {
        c.drawRect(24, 24, 588, 768, st.border);
        c.drawRect(24, 24, 588, 78, st.border);
        c.drawText(m.workshopName.toUpperCase(Locale.US) + " — " + subtitle, 34, 43, st.title);
        String dateStr = new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(new Date());
        c.drawText("Proyecto: " + m.projectName + "   |   Figura: " + m.shape.label + "   |   Fecha: " + dateStr, 34, 60, st.body);
        if ("PLANO DE FABRICACIÓN".equals(subtitle) && m.cornerAngleSummary != null) {
            c.drawText(m.cornerAngleSummary, 34, 72, st.dim);
        }
    }

    private static File write(Context context, PdfDocument doc, String prefix) throws Exception {
        File dir = new File(context.getCacheDir(), "planos");
        if (!dir.exists()) dir.mkdirs();
        File outFile = new File(dir, prefix + System.currentTimeMillis() + ".pdf");
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            doc.writeTo(fos);
        }
        doc.close();
        return outFile;
    }

    private static double[][] outerPoly(ProjectModel m) {
        if (m.outerPoly != null && m.outerPoly.length >= 3) return m.outerPoly;
        double w = Math.max(10.0, m.widthCm) / 2.0;
        double h = Math.max(10.0, m.heightCm) / 2.0;
        return new double[][]{{-w, -h}, {w, -h}, {w, h}, {-w, h}};
    }

    private static double[] bbox(double[][] poly) {
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (double[] p : poly) {
            minX = Math.min(minX, p[0]);
            minY = Math.min(minY, p[1]);
            maxX = Math.max(maxX, p[0]);
            maxY = Math.max(maxY, p[1]);
        }
        return new double[]{minX, minY, maxX, maxY};
    }

    // ---------------------------------------------------------------- dibujo del proyecto

    private static void drawProject(Canvas c, ProjectModel m, Xf xf, Styles st, boolean labels) {
        for (ProjectModel.CutPiece seg : m.innerSegments) {
            if (isAngled(seg)) {
                Path p = buildBarPolygonPdf(seg, m.infillFaceCm, xf);
                c.drawPath(p, st.angledFill);
                c.drawPath(p, st.infillStroke);
            }
        }
        for (ProjectModel.CutPiece seg : m.innerSegments) {
            if (!isAngled(seg)) {
                Path p = buildBarPolygonPdf(seg, m.infillFaceCm, xf);
                c.drawPath(p, st.postFill);
                c.drawPath(p, st.infillStroke);
            }
        }
        for (ProjectModel.CutPiece seg : m.outerSegments) {
            Path p = buildBarPolygonPdf(seg, m.frameFaceCm, xf);
            c.drawPath(p, st.frameFill);
            c.drawPath(p, st.frameStroke);
        }

        if (!labels) return;
        for (ProjectModel.PieceDetail d : m.pieces) {
            boolean frame = "Marco".equals(d.group);
            String txt = labelText(d);
            Paint tp = frame ? st.labelFrame : st.labelPost;
            double shift = 0.0;
            if (!frame && d.totalInNumber > 1) {
                shift = ((d.seqInNumber % 2) == 0 ? 0.18 : -0.18) * d.lengthCm;
            }
            float px = xf.x(d.centerX + d.ux * shift);
            float py = xf.y(d.centerY + d.uy * shift);
            float tw = tp.measureText(txt);
            c.drawRect(px - tw / 2f - 1.5f, py - 6f, px + tw / 2f + 1.5f, py + 2.5f, st.halo);
            c.drawText(txt, px - tw / 2f, py + 0.5f, tp);
        }
    }

    private static boolean isAngled(ProjectModel.CutPiece seg) {
        double dx = seg.x2 - seg.x1;
        double dy = seg.y2 - seg.y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return false;
        return Math.abs(dx / len) > 0.08 && Math.abs(dy / len) > 0.08;
    }

    private static Path buildBarPolygonPdf(ProjectModel.CutPiece seg, double faceCm, Xf xf) {
        Path path = new Path();
        if (seg.contour2D != null && seg.contour2D.length >= 3) {
            for (int i = 0; i < seg.contour2D.length; i++) {
                float px = xf.x(seg.contour2D[i][0]);
                float py = xf.y(seg.contour2D[i][1]);
                if (i == 0) path.moveTo(px, py);
                else path.lineTo(px, py);
            }
            path.close();
            return path;
        }

        double dx = seg.x2 - seg.x1;
        double dy = seg.y2 - seg.y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return path;

        double ux = dx / len;
        double uy = dy / len;
        double half = Math.max(faceCm, 2.0) / 2.0;
        double nx = -uy * half;
        double ny = ux * half;

        double[][] pts = new double[][]{
                {seg.x1 + nx, seg.y1 + ny},
                {seg.x2 + nx, seg.y2 + ny},
                {seg.x2 - nx, seg.y2 - ny},
                {seg.x1 - nx, seg.y1 - ny}
        };
        for (int i = 0; i < 4; i++) {
            float px = xf.x(pts[i][0]);
            float py = xf.y(pts[i][1]);
            if (i == 0) path.moveTo(px, py);
            else path.lineTo(px, py);
        }
        path.close();
        return path;
    }

    // ---------------------------------------------------------------- cotas

    private static class Bar {
        double xmin, xmax, ymin, ymax, cx, cy;
    }

    private static class GapDim {
        double a, b;       // límites del espacio (cm) en el eje medido
        double from;       // coordenada transversal (cm) donde nacen las líneas de extensión
        double value;
        int count = 1;
    }

    private static void drawWorkshopDimensions(Canvas c, ProjectModel m, Xf xf, Styles st, double[] ob) {
        double[] ib = bbox(m.openingPoly != null && m.openingPoly.length >= 3 ? m.openingPoly : outerPoly(m));
        float oL = xf.x(ob[0]), oR = xf.x(ob[2]), oT = xf.y(ob[3]), oB = xf.y(ob[1]);
        float iL = xf.x(ib[0]), iR = xf.x(ib[2]), iT = xf.y(ib[3]), iB = xf.y(ib[1]);

        // Marco: ancho / alto totales (nivel externo) y abertura interior (nivel cercano)
        dimHoriz(c, oL, oR, oB + 34f, oB, oB, fmt(ob[2] - ob[0]), st);
        dimHoriz(c, iL, iR, oB + 18f, iB, iB, fmt(ib[2] - ib[0]), st);
        dimVert(c, oT, oB, oL - 34f, oL, oL, fmt(ob[3] - ob[1]), st);
        dimVert(c, iT, iB, oL - 18f, iL, iL, fmt(ib[3] - ib[1]), st);

        // Grosor (cara) del perfil del marco: una sola vez, esquina superior izquierda
        if (m.shape == ProjectModel.ShapeType.RECTANGLE) {
            dimHoriz(c, oL, iL, oT - 24f, oT, oT, fmt(m.frameFaceCm), st);
        }

        String note = String.format(Locale.US, "MARCO: %s | cara %.2f cm x fondo %.2f cm | %s",
                m.frameProfileName, m.frameFaceCm, m.frameDepthCm,
                m.shape == ProjectModel.ShapeType.RECTANGLE
                        ? (m.frameMitreCut ? "esquinas a 45° (x4)" : "esquinas a tope 90°")
                        : String.format(Locale.US, "esquinas %.1f° (x%d)", ((m.shape.sides - 2) * 180.0 / m.shape.sides) / 2.0, m.shape.sides));
        c.drawText(note, oL, oB + 50f, st.small);

        // Luces entre postes: una cota por cada grupo de espacios iguales
        List<Bar> verts = new ArrayList<>();
        List<Bar> horis = new ArrayList<>();
        for (ProjectModel.CutPiece seg : m.innerSegments) {
            if (seg.contour2D == null || seg.contour2D.length < 3) continue;
            double dx = seg.x2 - seg.x1;
            double dy = seg.y2 - seg.y1;
            double len = Math.hypot(dx, dy);
            if (len < 0.1) continue;
            Bar b = new Bar();
            b.xmin = b.ymin = Double.MAX_VALUE;
            b.xmax = b.ymax = -Double.MAX_VALUE;
            for (double[] p : seg.contour2D) {
                b.xmin = Math.min(b.xmin, p[0]);
                b.xmax = Math.max(b.xmax, p[0]);
                b.ymin = Math.min(b.ymin, p[1]);
                b.ymax = Math.max(b.ymax, p[1]);
            }
            b.cx = (b.xmin + b.xmax) / 2.0;
            b.cy = (b.ymin + b.ymax) / 2.0;
            if (Math.abs(dx / len) < 0.08) verts.add(b);
            else if (Math.abs(dy / len) < 0.08) horis.add(b);
        }

        boolean rect = m.shape == ProjectModel.ShapeType.RECTANGLE;
        List<GapDim> gx = gapGroups(verts, true, rect, ib);
        for (GapDim g : gx) {
            float xa = xf.x(g.a);
            float xb = xf.x(g.b);
            float yFrom = xf.y(g.from);
            dimHoriz(c, xa, xb, oT - 12f, yFrom, yFrom, gapText(g), st);
        }
        List<GapDim> gy = gapGroups(horis, false, rect, ib);
        for (GapDim g : gy) {
            float ya = xf.y(g.b);
            float yb = xf.y(g.a);
            float xFrom = xf.x(g.from);
            dimVert(c, ya, yb, oR + 12f, xFrom, xFrom, gapText(g), st);
        }

        if (m.infillType == ProjectModel.InfillType.DIAGONAL && m.clearSpacingCm > 0) {
            c.drawText(String.format(Locale.US, "Luz perpendicular entre diagonales: %.1f cm", m.clearSpacingCm),
                    oL, oB + 60f, st.small);
        }
    }

    private static String gapText(GapDim g) {
        return g.count > 1 ? String.format(Locale.US, "%.1f (x%d)", g.value, g.count)
                : String.format(Locale.US, "%.1f", g.value);
    }

    private static String fmt(double v) {
        return String.format(Locale.US, "%.1f", v);
    }

    /** Agrupa los espacios iguales y devuelve el primero de cada grupo. alongX=true: postes verticales (se mide en X). */
    private static List<GapDim> gapGroups(List<Bar> bars, final boolean alongX, boolean rect, double[] ib) {
        List<GapDim> reps = new ArrayList<>();
        if (bars.isEmpty()) return reps;
        List<Bar> sorted = new ArrayList<>(bars);
        Collections.sort(sorted, new Comparator<Bar>() {
            @Override
            public int compare(Bar p, Bar q) {
                return alongX ? Double.compare(p.cx, q.cx) : Double.compare(p.cy, q.cy);
            }
        });

        List<GapDim> all = new ArrayList<>();
        if (rect) {
            Bar f = sorted.get(0);
            double span = alongX ? (ib[3] - ib[1]) : (ib[2] - ib[0]);
            double ext = alongX ? (f.ymax - f.ymin) : (f.xmax - f.xmin);
            double gap = alongX ? (f.xmin - ib[0]) : (f.ymin - ib[1]);
            if (ext >= 0.6 * span && gap > 0.3) {
                GapDim g = new GapDim();
                g.a = alongX ? ib[0] : ib[1];
                g.b = alongX ? f.xmin : f.ymin;
                g.from = alongX ? f.ymax : f.xmax;
                g.value = gap;
                all.add(g);
            }
        }
        for (int i = 0; i + 1 < sorted.size(); i++) {
            Bar p = sorted.get(i);
            Bar q = sorted.get(i + 1);
            double gap = alongX ? (q.xmin - p.xmax) : (q.ymin - p.ymax);
            if (gap <= 0.3) continue;
            double lo = alongX ? Math.max(p.ymin, q.ymin) : Math.max(p.xmin, q.xmin);
            double hi = alongX ? Math.min(p.ymax, q.ymax) : Math.min(p.xmax, q.xmax);
            double minLen = alongX ? Math.min(p.ymax - p.ymin, q.ymax - q.ymin) : Math.min(p.xmax - p.xmin, q.xmax - q.xmin);
            if (hi - lo < 0.5 * minLen) continue;
            GapDim g = new GapDim();
            g.a = alongX ? p.xmax : p.ymax;
            g.b = alongX ? q.xmin : q.ymin;
            g.from = hi;
            g.value = gap;
            all.add(g);
        }
        if (rect) {
            Bar l = sorted.get(sorted.size() - 1);
            double span = alongX ? (ib[3] - ib[1]) : (ib[2] - ib[0]);
            double ext = alongX ? (l.ymax - l.ymin) : (l.xmax - l.xmin);
            double gap = alongX ? (ib[2] - l.xmax) : (ib[3] - l.ymax);
            if (ext >= 0.6 * span && gap > 0.3) {
                GapDim g = new GapDim();
                g.a = alongX ? l.xmax : l.ymax;
                g.b = alongX ? ib[2] : ib[3];
                g.from = alongX ? l.ymax : l.xmax;
                g.value = gap;
                all.add(g);
            }
        }

        for (GapDim g : all) {
            GapDim found = null;
            for (GapDim r : reps) {
                if (Math.abs(r.value - g.value) <= 0.06) {
                    found = r;
                    break;
                }
            }
            if (found == null) reps.add(g);
            else found.count++;
        }
        return reps;
    }

    private static void arrowHead(Canvas c, float tipX, float tipY, float dirX, float dirY, Styles st) {
        float len = 4.2f;
        float hw = 1.5f;
        float bx = tipX - dirX * len;
        float by = tipY - dirY * len;
        Path p = new Path();
        p.moveTo(tipX, tipY);
        p.lineTo(bx - dirY * hw, by + dirX * hw);
        p.lineTo(bx + dirY * hw, by - dirX * hw);
        p.close();
        c.drawPath(p, st.arrow);
    }

    /** Cota horizontal: yFromA/yFromB = y de donde nacen las líneas de extensión. */
    private static void dimHoriz(Canvas c, float x1, float x2, float yLine, float yFromA, float yFromB,
                                 String text, Styles st) {
        float xa = Math.min(x1, x2);
        float xb = Math.max(x1, x2);
        float sA = yLine > yFromA ? 1f : -1f;
        float sB = yLine > yFromB ? 1f : -1f;
        c.drawLine(xa, yFromA + sA * 2f, xa, yLine + sA * 3f, st.dimExt);
        c.drawLine(xb, yFromB + sB * 2f, xb, yLine + sB * 3f, st.dimExt);
        c.drawLine(xa, yLine, xb, yLine, st.dimLine);
        if (xb - xa >= 12f) {
            arrowHead(c, xa, yLine, -1f, 0f, st);
            arrowHead(c, xb, yLine, 1f, 0f, st);
        } else {
            arrowHead(c, xa, yLine, 1f, 0f, st);
            arrowHead(c, xb, yLine, -1f, 0f, st);
            c.drawLine(xa - 6f, yLine, xa, yLine, st.dimLine);
            c.drawLine(xb, yLine, xb + 6f, yLine, st.dimLine);
        }
        float tw = st.small.measureText(text);
        float tx = (xa + xb) / 2f - tw / 2f;
        c.drawRect(tx - 1f, yLine - 9f, tx + tw + 1f, yLine - 1f, st.halo);
        c.drawText(text, tx, yLine - 2.2f, dimText(st));
    }

    private static void dimVert(Canvas c, float y1, float y2, float xLine, float xFromA, float xFromB,
                                String text, Styles st) {
        float ya = Math.min(y1, y2);
        float yb = Math.max(y1, y2);
        float sA = xLine > xFromA ? 1f : -1f;
        float sB = xLine > xFromB ? 1f : -1f;
        c.drawLine(xFromA + sA * 2f, ya, xLine + sA * 3f, ya, st.dimExt);
        c.drawLine(xFromB + sB * 2f, yb, xLine + sB * 3f, yb, st.dimExt);
        c.drawLine(xLine, ya, xLine, yb, st.dimLine);
        if (yb - ya >= 12f) {
            arrowHead(c, xLine, ya, 0f, -1f, st);
            arrowHead(c, xLine, yb, 0f, 1f, st);
        } else {
            arrowHead(c, xLine, ya, 0f, 1f, st);
            arrowHead(c, xLine, yb, 0f, -1f, st);
            c.drawLine(xLine, ya - 6f, xLine, ya, st.dimLine);
            c.drawLine(xLine, yb, xLine, yb + 6f, st.dimLine);
        }
        float tw = st.small.measureText(text);
        c.save();
        c.rotate(-90f, xLine, (ya + yb) / 2f);
        float tx = xLine - tw / 2f;
        float ty = (ya + yb) / 2f;
        c.drawRect(tx - 1f, ty - 9f - 0.5f, tx + tw + 1f, ty - 1f, st.halo);
        c.drawText(text, tx, ty - 2.2f, dimText(st));
        c.restore();
    }

    private static Paint dimTextPaint;

    private static Paint dimText(Styles st) {
        if (dimTextPaint == null) {
            dimTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            dimTextPaint.setColor(Color.parseColor("#0B5394"));
            dimTextPaint.setTextSize(7.2f);
            dimTextPaint.setFakeBoldText(true);
        }
        return dimTextPaint;
    }

    // ---------------------------------------------------------------- resumen de material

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
