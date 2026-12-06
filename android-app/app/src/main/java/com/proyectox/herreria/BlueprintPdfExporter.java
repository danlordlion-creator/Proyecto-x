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
import java.util.Date;
import java.util.List;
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
        float sc = (float) (185.0 / maxDim);
        float cx = (drawLeft + drawRight) / 2f;
        float cy = (drawTop + drawBottom) / 2f - 8f;

        Paint frameFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        frameFill.setColor(Color.parseColor("#CBD5E1"));
        frameFill.setStyle(Paint.Style.FILL);

        Paint frameStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        frameStroke.setColor(Color.parseColor("#334155"));
        frameStroke.setStyle(Paint.Style.STROKE);
        frameStroke.setStrokeWidth(1.2f);

        Paint infillFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        infillFill.setColor(Color.parseColor("#F59E0B"));
        infillFill.setStyle(Paint.Style.FILL);

        Paint infillStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        infillStroke.setColor(Color.parseColor("#92400E"));
        infillStroke.setStyle(Paint.Style.STROKE);
        infillStroke.setStrokeWidth(1.0f);

        float facePx = Math.max(4f, (float) (m.frameFaceCm * sc));

        if (m.shape == ProjectModel.ShapeType.RECTANGLE && m.frameMitreCut) {
            float hwIn = (float) ((m.innerWidthCm / 2.0) * sc);
            float hhIn = (float) ((m.innerHeightCm / 2.0) * sc);
            float hwOut = hwIn + facePx;
            float hhOut = hhIn + facePx;

            double[][][] trapezoids = new double[][][]{
                    {{-hwOut, -hhOut}, {hwOut, -hhOut}, {hwIn, -hhIn}, {-hwIn, -hhIn}},
                    {{-hwIn, hhIn}, {hwIn, hhIn}, {hwOut, hhOut}, {-hwOut, hhOut}},
                    {{-hwOut, -hhOut}, {-hwIn, -hhIn}, {-hwIn, hhIn}, {-hwOut, hhOut}},
                    {{hwIn, -hhIn}, {hwOut, -hhOut}, {hwOut, hhOut}, {hwIn, hhIn}}
            };
            for (double[][] poly : trapezoids) {
                Path p = new Path();
                for (int i = 0; i < 4; i++) {
                    float px = (float) (cx + poly[i][0]);
                    float py = (float) (cy - poly[i][1]);
                    if (i == 0) p.moveTo(px, py);
                    else p.lineTo(px, py);
                }
                p.close();
                c.drawPath(p, frameFill);
                c.drawPath(p, frameStroke);
            }
        } else {
            for (ProjectModel.CutPiece seg : m.outerSegments) {
                Path p = buildBarPolygonPdf(seg.x1, seg.y1, seg.x2, seg.y2, m.frameFaceCm, sc, cx, cy);
                c.drawPath(p, frameFill);
                c.drawPath(p, frameStroke);
            }
        }

        c.save();
        Path innerClip = buildInnerClipPdf(m, sc, cx, cy);
        if (innerClip != null) {
            c.clipPath(innerClip);
        }
        for (int i = 0; i < m.innerSegments.size(); i++) {
            ProjectModel.CutPiece seg = m.innerSegments.get(i);
            Path p = buildJointTrimmedBarPdf(m.innerSegments, i, seg, m.infillFaceCm, sc, cx, cy);
            c.drawPath(p, infillFill);
            c.drawPath(p, infillStroke);
        }
        c.restore();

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

    private static Path buildJointTrimmedBarPdf(List<ProjectModel.CutPiece> allInner,
                                               int selfIndex,
                                               ProjectModel.CutPiece seg,
                                               double faceCm, float sc, float cx, float cy) {
        double dx = seg.x2 - seg.x1;
        double dy = seg.y2 - seg.y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return new Path();

        double ux = dx / len;
        double uy = dy / len;
        double half = Math.max(faceCm, 2.0) / 2.0;

        double tStart = 0.0;
        double tEnd = len;

        for (int j = 0; j < allInner.size(); j++) {
            if (j == selfIndex) continue;
            ProjectModel.CutPiece other = allInner.get(j);
            double odx = other.x2 - other.x1;
            double ody = other.y2 - other.y1;
            double olen = Math.hypot(odx, ody);
            if (olen < 1.0) continue;

            double cross = Math.abs(ux * (ody / olen) - uy * (odx / olen));
            if (cross < 0.15) continue;

            double rxs = seg.x2 - seg.x1;
            double rys = seg.y2 - seg.y1;
            double qpx = other.x2 - other.x1;
            double qpy = other.y2 - other.y1;
            double denom = rxs * qpy - rys * qpx;
            if (Math.abs(denom) < 1e-7) continue;

            double t = ((other.x1 - seg.x1) * qpy - (other.y1 - seg.y1) * qpx) / denom;
            double u = ((other.x1 - seg.x1) * rys - (other.y1 - seg.y1) * rxs) / denom;
            if (t >= -0.05 && t <= 1.05 && u >= -0.05 && u <= 1.05) {
                double tHit = t * len;
                double clearance = (half + 0.05) / Math.max(0.25, cross);
                if (tHit < len * 0.5) {
                    tStart = Math.max(tStart, tHit + clearance);
                } else {
                    tEnd = Math.min(tEnd, tHit - clearance);
                }
            }
        }

        if (tEnd - tStart < 0.4) return new Path();

        return buildBarPolygonPdf(
                seg.x1 + ux * tStart, seg.y1 + uy * tStart,
                seg.x1 + ux * tEnd, seg.y1 + uy * tEnd,
                faceCm, sc, cx, cy
        );
    }

    private static Path buildInnerClipPdf(ProjectModel m, float sc, float cx, float cy) {
        Path p = new Path();
        if (m.shape == ProjectModel.ShapeType.RECTANGLE) {
            float hw = (float) ((m.innerWidthCm / 2.0) * sc);
            float hh = (float) ((m.innerHeightCm / 2.0) * sc);
            p.moveTo(cx - hw, cy + hh);
            p.lineTo(cx + hw, cy + hh);
            p.lineTo(cx + hw, cy - hh);
            p.lineTo(cx - hw, cy - hh);
            p.close();
            return p;
        }
        int n = m.shape.sides;
        double spanOut = m.isOuterMeasure
                ? Math.max(15.0, m.widthCm)
                : Math.max(15.0, m.widthCm + 2.0 * m.frameFaceCm);
        double apothemIn = Math.max(2.0, spanOut / 2.0 - m.frameFaceCm);
        double radiusIn = apothemIn / Math.cos(Math.PI / n);
        double startAngle = (n == 6) ? 0.0 : (Math.PI / n);
        for (int i = 0; i < n; i++) {
            double ang = startAngle + i * (2.0 * Math.PI / n);
            float px = (float) (cx + radiusIn * Math.cos(ang) * sc);
            float py = (float) (cy - radiusIn * Math.sin(ang) * sc);
            if (i == 0) p.moveTo(px, py);
            else p.lineTo(px, py);
        }
        p.close();
        return p;
    }

    private static Path buildBarPolygonPdf(double x1, double y1, double x2, double y2,
                                           double faceCm, float sc, float cx, float cy) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        Path path = new Path();
        if (len < 0.1) return path;

        double ux = dx / len;
        double uy = dy / len;
        double half = Math.max(faceCm, 2.0) / 2.0;
        double nx = -uy * half;
        double ny = ux * half;

        double[][] pts = new double[][]{
                {x1 + nx, y1 + ny},
                {x2 + nx, y2 + ny},
                {x2 - nx, y2 - ny},
                {x1 - nx, y1 - ny}
        };

        for (int i = 0; i < 4; i++) {
            float px = (float) (cx + pts[i][0] * sc);
            float py = (float) (cy - pts[i][1] * sc);
            if (i == 0) path.moveTo(px, py);
            else path.lineTo(px, py);
        }
        path.close();
        return path;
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
