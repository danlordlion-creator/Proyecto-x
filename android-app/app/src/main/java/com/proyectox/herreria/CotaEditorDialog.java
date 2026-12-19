package com.proyectox.herreria;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pantalla de edicion de cotas que se abre ANTES de generar el PDF de taller.
 * Muestra el dibujo tal como saldra en el PDF (mismo recuadro, misma escala) con las cotas de luz
 * automaticas. Se puede: eliminar cotas, agregar una cota tocando el espacio entre postes y elegir
 * si es de luz (entre caras) o de centro a centro. "Aceptar" devuelve la lista editada.
 */
final class CotaEditorDialog {

    interface OnAccept {
        void onAccept(List<GapDimensions.Gap> edited);
    }

    private static final int MODE_DELETE = 0;
    private static final int MODE_ADD_CLEAR = 1;
    private static final int MODE_ADD_CENTER = 2;

    private CotaEditorDialog() {
    }

    static void show(Context ctx, ProjectModel model, List<GapDimensions.Gap> autoGaps, OnAccept onAccept) {
        final Dialog dlg = new Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setCancelable(true);

        final EditorView view = new EditorView(ctx, model, autoGaps);
        final float dp = ctx.getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0F172A"));
        root.setPadding(Math.round(8 * dp), Math.round(8 * dp), Math.round(8 * dp), Math.round(8 * dp));

        final TextView title = new TextView(ctx);
        title.setText("EDITOR DE COTAS (así saldrá en el PDF de taller)");
        title.setTextColor(Color.parseColor("#F8FAFC"));
        title.setTextSize(13f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);

        // Escalera helicoidal: dos hojas (el peldaño y la escalera completa).
        // Cubo / cajon: cuatro hojas: cara delantera, cara lateral, cara trasera y cara aerea, cada una con sus cotas.
        final boolean cube = view.cube;
        final boolean helical = model.shape.isHelical();
        final boolean straight = view.straight;
        final List<Button> sheetButtons = new ArrayList<>();
        if (cube) {
            String[] names = {"Hoja 1 · Cara 1", "Hoja 2 · Cara 2", "Hoja 3 · Cara 3", "Hoja 4 · Aérea"};
            for (String n : names) sheetButtons.add(plainButton(ctx, n, "#0EA5E9", "#0F172A"));
        } else if (helical || straight) {
            sheetButtons.add(plainButton(ctx, "Hoja 1: Peldaño", "#0EA5E9", "#0F172A"));
            sheetButtons.add(plainButton(ctx, "Hoja 2: Escalera completa", "#0EA5E9", "#0F172A"));
        }
        for (int row = 0; row * 2 < sheetButtons.size(); row++) {
            LinearLayout sheets = new LinearLayout(ctx);
            sheets.setOrientation(LinearLayout.HORIZONTAL);
            for (int k = row * 2; k < Math.min(sheetButtons.size(), row * 2 + 2); k++) {
                sheets.addView(sheetButtons.get(k), weight(dp, k % 2 == 0 ? 0 : 6));
            }
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = Math.round(4 * dp);
            root.addView(sheets, slp);
        }

        final TextView hint = new TextView(ctx);
        hint.setTextColor(Color.parseColor("#38BDF8"));
        hint.setTextSize(12f);
        hint.setPadding(0, Math.round(4 * dp), 0, Math.round(4 * dp));
        root.addView(hint);

        LinearLayout modes = new LinearLayout(ctx);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        final Button bDel = modeButton(ctx, "Eliminar");
        final Button bClear = modeButton(ctx, "+ Luz");
        final Button bCenter = modeButton(ctx, "+ Centro a centro");
        modes.addView(bDel, weight(dp, 0));
        modes.addView(bClear, weight(dp, 6));
        modes.addView(bCenter, weight(dp, 6));
        root.addView(modes);

        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        vp.topMargin = Math.round(6 * dp);
        vp.bottomMargin = Math.round(6 * dp);
        root.addView(view, vp);

        LinearLayout tools = new LinearLayout(ctx);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        Button bUndo = plainButton(ctx, "Deshacer", "#475569", "#FFFFFF");
        Button bReset = plainButton(ctx, "Restaurar automáticas", "#475569", "#FFFFFF");
        tools.addView(bUndo, weight(dp, 0));
        tools.addView(bReset, weight(dp, 6));
        root.addView(tools);

        LinearLayout ends = new LinearLayout(ctx);
        ends.setOrientation(LinearLayout.HORIZONTAL);
        Button bCancel = plainButton(ctx, "Cancelar", "#EF4444", "#FFFFFF");
        Button bOk = plainButton(ctx, "Aceptar y generar PDF", "#10B981", "#0F172A");
        LinearLayout.LayoutParams lpc = weight(dp, 0);
        lpc.topMargin = Math.round(6 * dp);
        LinearLayout.LayoutParams lpo = weight(dp, 6);
        lpo.topMargin = Math.round(6 * dp);
        ends.addView(bCancel, lpc);
        ends.addView(bOk, lpo);
        root.addView(ends);

        final Runnable refresh = () -> {
            bDel.setAlpha(view.mode == MODE_DELETE ? 1f : 0.45f);
            bClear.setAlpha(view.mode == MODE_ADD_CLEAR ? 1f : 0.45f);
            bCenter.setAlpha(view.mode == MODE_ADD_CENTER ? 1f : 0.45f);
            for (int k = 0; k < sheetButtons.size(); k++) sheetButtons.get(k).setAlpha(view.page == k ? 1f : 0.45f);
            if (cube) {
                title.setText("EDITOR DE COTAS · " + BlueprintPdfExporter.cubeFaceTitle(view.page)
                        + " (así saldrá en el PDF de taller)");
            } else if (helical || straight) {
                title.setText(view.page == 0
                        ? "EDITOR DE COTAS · Hoja 1 de 2: el peldaño (así saldrá en el PDF de taller)"
                        : "EDITOR DE COTAS · Hoja 2 de 2: escalera completa (así saldrá en el PDF de taller)");
            }
            String what;
            if (view.mode == MODE_DELETE) {
                what = "Toca la cota que quieras quitar (su número o su línea).";
            } else if (view.overviewPage() && straight) {
                what = "Toca donde quieras la cota: de lado, la orilla izquierda = altura, debajo del piso = largo en planta, "
                        + "un peldaño = su altura (1o = sube, 2o = avanza), la zanca = su largo, un triángulo = sus medidas, "
                        + "el pasamanos = su altura; planta: abajo = ancho, izquierda = largo, derecha = huella, arriba = peldaño.";
            } else if (view.overviewPage()) {
                what = "Toca donde quieras la cota: planta arriba = ancho del peldaño, planta abajo = diámetro; "
                        + "vista de lado: un peldaño = su altura desde el piso, el poste = su largo, "
                        + "debajo del piso = diámetro, orilla izquierda = altura de cada escalón.";
            } else {
                String kind = view.mode == MODE_ADD_CLEAR ? "LUZ (entre caras)" : "CENTRO A CENTRO";
                what = "Toca el espacio entre dos postes para su cota de " + kind + ". "
                        + "Toca un poste en diagonal (en cualquier punta) para su cota de ALTURA INICIAL y FINAL. "
                        + (GapDimensions.regularPolygon(model)
                        ? "Toca una pieza del marco para el largo de esa ARISTA (otra vez = cota EXTERIOR de ese lado)."
                        : "Toca el marco (arriba/abajo = ancho, lados = alto) para la cota EXTERIOR.");
            }
            hint.setText(String.format(Locale.US, "Cotas: %d  ·  %s",
                    view.overviewPage() ? view.ov.size() : view.cur().size(), what));
            view.invalidate();
        };
        view.onChanged = refresh;

        bDel.setOnClickListener(v -> {
            view.mode = MODE_DELETE;
            refresh.run();
        });
        bClear.setOnClickListener(v -> {
            view.mode = MODE_ADD_CLEAR;
            refresh.run();
        });
        bCenter.setOnClickListener(v -> {
            view.mode = MODE_ADD_CENTER;
            refresh.run();
        });
        for (int k = 0; k < sheetButtons.size(); k++) {
            final int pg = k;
            sheetButtons.get(k).setOnClickListener(v -> {
                view.page = pg;
                refresh.run();
            });
        }
        bUndo.setOnClickListener(v -> view.undo());
        bReset.setOnClickListener(v -> view.resetToAuto());
        bCancel.setOnClickListener(v -> dlg.dismiss());
        bOk.setOnClickListener(v -> {
            List<GapDimensions.Gap> out = view.snapshot(0);
            model.pdfOvDims = (helical || straight) ? view.ovSnapshot() : null;
            model.pdfGapsSide = cube ? view.snapshot(CubeBox.FACE_SIDE) : null;
            model.pdfGapsBack = cube ? view.snapshot(CubeBox.FACE_BACK) : null;
            model.pdfGapsTop = cube ? view.snapshot(CubeBox.FACE_TOP) : null;
            dlg.dismiss();
            onAccept.onAccept(out);
        });

        dlg.setContentView(root);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.parseColor("#0F172A")));
            dlg.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
        refresh.run();
        dlg.show();
    }

    private static LinearLayout.LayoutParams weight(float dp, int startMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Math.round(46 * dp), 1f);
        lp.setMarginStart(Math.round(startMarginDp * dp));
        return lp;
    }

    private static Button modeButton(Context ctx, String text) {
        return plainButton(ctx, text, "#F59E0B", "#0F172A");
    }

    private static Button plainButton(Context ctx, String text, String bg, String fg) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setMaxLines(1);
        b.setTextSize(11f);
        b.setTextColor(Color.parseColor(fg));
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor(bg)));
        return b;
    }

    // ------------------------------------------------------------------

    private static final class EditorView extends View {

        final ProjectModel model;
        /** Cubo: 4 hojas (una por cara); los demas diseños: 1 (o 2 con la escalera helicoidal). */
        final boolean cube;
        final boolean helical;
        /** Escalera recta: hoja 2 con la escalera completa (vista de lado y planta). */
        final boolean straight;
        /** Cotas automaticas, espacios donde se puede agregar y cotas editadas, por hoja (cara del cubo). */
        final List<List<GapDimensions.Gap>> auto = new ArrayList<>();
        final List<List<GapDimensions.Gap>> candidates = new ArrayList<>();
        List<List<GapDimensions.Gap>> gaps = new ArrayList<>();
        /** Cotas de la hoja 2 de la escalera helicoidal (escalera completa): {tipo, peldaño}. */
        List<int[]> ov = HelicalOverview.defaultDims();
        /** Hoja que se esta editando. */
        int page = 0;
        /** Centro de cada cota de la hoja 2 de la escalera dibujada: {indice, x, y} en pt del PDF. */
        final List<float[]> ovMarks = new ArrayList<>();
        /** Donde quedo dibujada cada cota de la hoja en turno: {indice, x1, y1, x2, y2, tx, ty} en pt del PDF. */
        final List<float[]> placed = new ArrayList<>();
        final List<Object[]> history = new ArrayList<>();
        int mode = MODE_DELETE;
        Runnable onChanged;

        private final Paint boxFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint boxStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint faceTitle = new Paint(Paint.ANTI_ALIAS_FLAG);

        // transformacion vista <- coordenadas del PDF (pt)
        private float viewK = 1f;
        private float viewOx = 0f;
        private float viewOy = 0f;
        private float boxL, boxT;
        // transformacion del dibujo: pt = cx + cm * sc
        private float[] tf = new float[]{1f, 0f, 0f};

        private float downX, downY;

        EditorView(Context ctx, ProjectModel m, List<GapDimensions.Gap> autoGaps) {
            super(ctx);
            this.model = m;
            this.cube = m.shape.isCube() && m.cubeData != null;
            this.helical = m.shape.isHelical();
            this.straight = m.shape.isStraightStair() && m.straightData != null;
            if (straight) ov = StraightStairOverview.defaultDims();
            // Hoja 1 (o cara delantera): las cotas que llegaron.
            List<GapDimensions.Gap> a0 = new ArrayList<>();
            if (autoGaps != null) {
                for (GapDimensions.Gap g : autoGaps) a0.add(g.copy());
            }
            auto.add(a0);
            candidates.add(GapDimensions.computeCandidates(m));
            if (cube) {
                // Caras lateral, trasera y aerea: sus cotas (las editadas antes o las automaticas).
                for (int f = CubeBox.FACE_SIDE; f <= CubeBox.FACE_TOP; f++) {
                    CubeBox.useFace(m, f);
                    try {
                        List<GapDimensions.Gap> af = new ArrayList<>();
                        for (GapDimensions.Gap g : BlueprintPdfExporter.cubeFaceGaps(m, f)) af.add(g.copy());
                        auto.add(af);
                        candidates.add(GapDimensions.computeCandidates(m));
                    } finally {
                        CubeBox.useFace(m, CubeBox.FACE_FRONT);
                    }
                }
            }
            for (List<GapDimensions.Gap> a : auto) gaps.add(copyList(a));

            boxFill.setColor(Color.WHITE);
            boxFill.setStyle(Paint.Style.FILL);
            boxStroke.setColor(Color.BLACK);
            boxStroke.setStyle(Paint.Style.STROKE);
            boxStroke.setStrokeWidth(1.2f);
            faceTitle.setColor(Color.parseColor("#0F172A"));
            faceTitle.setTextSize(9f);
            faceTitle.setFakeBoldText(true);
            faceTitle.setTextAlign(Paint.Align.RIGHT);
        }

        private static List<GapDimensions.Gap> copyList(List<GapDimensions.Gap> l) {
            List<GapDimensions.Gap> out = new ArrayList<>();
            for (GapDimensions.Gap g : l) out.add(g.copy());
            return out;
        }

        /** true = hoja 2 de la escalera helicoidal (escalera completa). */
        boolean overviewPage() {
            return (helical || straight) && !cube && page == 1;
        }

        /** Indice de la lista de cotas de la hoja en turno. */
        private int listIndex() {
            return cube ? Math.max(0, Math.min(gaps.size() - 1, page)) : 0;
        }

        List<GapDimensions.Gap> cur() {
            return gaps.get(listIndex());
        }

        List<GapDimensions.Gap> snapshot(int idx) {
            if (idx < 0 || idx >= gaps.size()) return new ArrayList<>();
            return copyList(gaps.get(idx));
        }

        List<int[]> ovSnapshot() {
            List<int[]> out = new ArrayList<>();
            for (int[] d : ov) out.add(new int[]{d[0], d[1]});
            return out;
        }

        private void pushHistory() {
            List<List<GapDimensions.Gap>> all = new ArrayList<>();
            for (List<GapDimensions.Gap> l : gaps) all.add(copyList(l));
            history.add(new Object[]{all, ovSnapshot()});
            if (history.size() > 60) history.remove(0);
        }

        @SuppressWarnings("unchecked")
        void undo() {
            if (history.isEmpty()) {
                Toast.makeText(getContext(), "No hay nada que deshacer", Toast.LENGTH_SHORT).show();
                return;
            }
            Object[] st = history.remove(history.size() - 1);
            gaps = (List<List<GapDimensions.Gap>>) st[0];
            ov = (List<int[]>) st[1];
            changed();
        }

        void resetToAuto() {
            pushHistory();
            if (overviewPage()) {
                ov = straight ? StraightStairOverview.defaultDims() : HelicalOverview.defaultDims();
            } else {
                int i = listIndex();
                List<GapDimensions.Gap> a = auto.get(i);
                if (cube && i > 0) {
                    // Las automaticas de esa cara (no las que se habian editado antes).
                    CubeBox.useFace(model, i);
                    try {
                        a = GapDimensions.compute(model);
                    } finally {
                        CubeBox.useFace(model, CubeBox.FACE_FRONT);
                    }
                }
                gaps.set(i, copyList(a));
            }
            changed();
        }

        private void changed() {
            if (onChanged != null) onChanged.run();
            invalidate();
        }

        /** Distancia de un punto a un poligono (0 si cae dentro), en cm. */
        private double distToPoly(double[][] poly, double x, double y) {
            boolean inside = false;
            double best = Double.MAX_VALUE;
            for (int i = 0, j = poly.length - 1; i < poly.length; j = i++) {
                double xi = poly[i][0], yi = poly[i][1], xj = poly[j][0], yj = poly[j][1];
                if (((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / (yj - yi) + xi)) inside = !inside;
                double dx = xj - xi, dy = yj - yi;
                double l2 = dx * dx + dy * dy;
                double t = l2 < 1e-9 ? 0.0 : Math.max(0.0, Math.min(1.0, ((x - xi) * dx + (y - yi) * dy) / l2));
                best = Math.min(best, Math.hypot(x - (xi + t * dx), y - (yi + t * dy)));
            }
            return inside ? 0.0 : best;
        }

        /**
         * Lado del marco que se toco: 0 = arriba, 1 = abajo, 2 = izquierda, 3 = derecha; -1 si no se toco el marco.
         * Arriba / abajo dan la cota de ancho exterior; los lados, la de alto (largo).
         */
        private int frameSideAt(double cmX, double cmY, double tolCm) {
            boolean hit = false;
            if (model.outerSegments != null) {
                for (ProjectModel.CutPiece seg : model.outerSegments) {
                    if (seg.contour2D == null || seg.contour2D.length < 3) continue;
                    if (distToPoly(seg.contour2D, cmX, cmY) <= tolCm) {
                        hit = true;
                        break;
                    }
                }
            }
            if (!hit) return -1;
            double[] bb = PdfDesignPainter.outerBounds(model);
            double mx = (bb[0] + bb[2]) / 2.0;
            double my = (bb[1] + bb[3]) / 2.0;
            double hw = Math.max(1e-6, (bb[2] - bb[0]) / 2.0);
            double hh = Math.max(1e-6, (bb[3] - bb[1]) / 2.0);
            double nxv = (cmX - mx) / hw;
            double nyv = (cmY - my) / hh;
            if (Math.abs(nyv) > Math.abs(nxv)) return nyv > 0 ? 0 : 1;
            return nxv < 0 ? 2 : 3;
        }

        private void addGap(List<GapDimensions.Gap> gl, GapDimensions.Gap fresh) {
            pushHistory();
            List<GapDimensions.Gap> list = cur();
            // Si ya habia una cota de ese mismo espacio (o lado / punta), se cambia por la nueva.
            for (int i = list.size() - 1; i >= 0; i--) {
                if (list.get(i).sameSpace(fresh)) list.remove(i);
            }
            list.add(fresh);
            changed();
        }

        /** Hoja 2 de la escalera: se ve la hoja entera con sus cotas (se tocan para quitarlas). */
        private void drawOverviewPage(Canvas c) {
            final float pl = 24f, pt = 24f, pr = 588f, pb = 768f;
            final float w = getWidth();
            final float h = getHeight();
            if (w <= 0 || h <= 0) return;
            viewK = Math.min(w / (pr - pl), h / (pb - pt));
            viewOx = (w - (pr - pl) * viewK) / 2f;
            viewOy = (h - (pb - pt) * viewK) / 2f;
            c.save();
            c.translate(viewOx, viewOy);
            c.scale(viewK, viewK);
            c.translate(-pl, -pt);
            c.drawRect(pl, pt, pr, pb, boxFill);
            ovMarks.clear();
            if (straight) {
                StraightStairOverview.drawPage(c, model, "ESCALERA COMPLETA — " + model.projectName, true, ov, ovMarks);
            } else {
                HelicalOverview.drawPage(c, model, "VISTA GENERAL DE LA ESCALERA — " + model.projectName, ov, ovMarks);
            }
            c.restore();
        }

        private void handleOverviewTap(float x, float y) {
            float px = (x - viewOx) / viewK + 24f;
            float py = (y - viewOy) / viewK + 24f;
            float density = getResources().getDisplayMetrics().density;
            if (mode == MODE_DELETE) {
                int best = -1;
                double bestD = Double.MAX_VALUE;
                for (float[] mk : ovMarks) {
                    double d = Math.hypot(px - mk[1], py - mk[2]) * viewK;
                    if (d < bestD) {
                        bestD = d;
                        best = (int) mk[0];
                    }
                }
                if (best >= 0 && best < ov.size() && bestD <= 34f * density) {
                    pushHistory();
                    ov.remove(best);
                    changed();
                } else {
                    Toast.makeText(getContext(), "Toca la cota que quieras quitar", Toast.LENGTH_SHORT).show();
                }
                return;
            }
            int[] pick;
            if (straight) {
                List<int[]> saved = model.pdfOvDims;
                model.pdfOvDims = ov;
                try {
                    pick = StraightStairOverview.pickDim(model, px, py);
                } finally {
                    model.pdfOvDims = saved;
                }
            } else {
                pick = HelicalOverview.pickDim(model, px, py);
            }
            if (pick == null) {
                Toast.makeText(getContext(), "Toca la planta o la vista de lado para agregar una cota",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            if ((straight ? StraightStairOverview.indexOf(ov, pick[0], pick[1])
                    : HelicalOverview.indexOf(ov, pick[0], pick[1])) >= 0) {
                Toast.makeText(getContext(), "Esa cota ya está en la hoja", Toast.LENGTH_SHORT).show();
                return;
            }
            pushHistory();
            ov.add(pick);
            changed();
        }

        /** Pone la cara de la hoja en turno (cubo); se regresa a la delantera con restoreFace(). */
        private void useFace() {
            if (cube) CubeBox.useFace(model, listIndex());
        }

        private void restoreFace() {
            if (cube) CubeBox.useFace(model, CubeBox.FACE_FRONT);
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            if (overviewPage()) {
                drawOverviewPage(c);
                return;
            }
            useFace();
            try {
                drawDesignPage(c, cur());
            } finally {
                restoreFace();
            }
        }

        private void drawDesignPage(Canvas c, List<GapDimensions.Gap> gl) {
            // Hoja 1: el recuadro del dibujo de la hoja 1 del PDF; hojas 2 a 4 del cubo: el recuadro grande.
            boolean faceSheet = cube && page > 0;
            final float L = faceSheet ? BlueprintPdfExporter.FACE_L : BlueprintPdfExporter.DRAW_L;
            final float T = faceSheet ? BlueprintPdfExporter.FACE_T : BlueprintPdfExporter.DRAW_T;
            final float R = faceSheet ? BlueprintPdfExporter.FACE_R : BlueprintPdfExporter.DRAW_R;
            final float B = faceSheet ? BlueprintPdfExporter.FACE_B : BlueprintPdfExporter.DRAW_B;
            final float dB = faceSheet ? B - 8f : B;
            final float boxW = R - L;
            final float boxH = B - T;
            final float w = getWidth();
            final float h = getHeight();
            if (w <= 0 || h <= 0) return;
            viewK = Math.min(w / boxW, h / boxH);
            viewOx = (w - boxW * viewK) / 2f;
            viewOy = (h - boxH * viewK) / 2f;
            boxL = L;
            boxT = T;

            c.save();
            c.translate(viewOx, viewOy);
            c.scale(viewK, viewK);
            c.translate(-L, -T);
            c.drawRect(L, T, R, B, boxFill);
            float pad = faceSheet ? BlueprintPdfExporter.designPad(model, gl, L, T, R, dB)
                    : BlueprintPdfExporter.designPad(model, gl);
            // En el editor NO se dibuja la numeracion de las piezas (tapaba cotas).
            tf = PdfDesignPainter.drawDesign(c, model, L, T, R, dB, pad, false);
            placed.clear();
            PdfDesignPainter.drawGapDims(c, model, gl, tf, L, T, R, dB, null, placed);
            if (cube) c.drawText(BlueprintPdfExporter.cubeFaceTitle(page), R - 8f, T + 13f, faceTitle);
            c.drawRect(L, T, R, B, boxStroke);
            c.restore();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getX();
                    downY = e.getY();
                    return true;
                case MotionEvent.ACTION_UP:
                    if (Math.hypot(e.getX() - downX, e.getY() - downY)
                            < 18f * getResources().getDisplayMetrics().density) {
                        handleTap(e.getX(), e.getY());
                    }
                    return true;
                default:
                    return true;
            }
        }

        private void handleTap(float x, float y) {
            if (overviewPage()) {
                handleOverviewTap(x, y);
                return;
            }
            useFace();
            try {
                handleDesignTap(x, y, cur(), candidates.get(listIndex()));
            } finally {
                restoreFace();
            }
        }

        /** Distancia (pt) de un punto a la cota dibujada (a su linea o a su texto). */
        private static double distToPlaced(float[] pl, float px, float py) {
            float vx = pl[3] - pl[1];
            float vy = pl[4] - pl[2];
            float l2 = vx * vx + vy * vy;
            float t = l2 < 1e-6f ? 0f : Math.max(0f, Math.min(1f, ((px - pl[1]) * vx + (py - pl[2]) * vy) / l2));
            double dLine = Math.hypot(px - (pl[1] + t * vx), py - (pl[2] + t * vy));
            double dText = Math.hypot(px - pl[5], py - pl[6]);
            return Math.min(dLine, dText);
        }

        private void handleDesignTap(float x, float y, List<GapDimensions.Gap> gl, List<GapDimensions.Gap> cands) {
            // pantalla -> pt del PDF
            float px = (x - viewOx) / viewK + boxL;
            float py = (y - viewOy) / viewK + boxT;
            float sc = tf[0];
            if (sc <= 0f) return;
            double cmX = (px - tf[1]) / sc;
            double cmY = (tf[2] - py) / sc;
            float density = getResources().getDisplayMetrics().density;

            if (mode == MODE_DELETE) {
                int best = -1;
                double bestD = Double.MAX_VALUE;
                for (float[] pl : placed) {
                    double d = distToPlaced(pl, px, py) * viewK; // en px de pantalla
                    if (d < bestD) {
                        bestD = d;
                        best = (int) pl[0];
                    }
                }
                if (best >= 0 && best < gl.size() && bestD <= 26f * density) {
                    pushHistory();
                    cur().remove(best);
                    changed();
                } else {
                    Toast.makeText(getContext(), "Toca la cota que quieras quitar (su número o su línea)",
                            Toast.LENGTH_SHORT).show();
                }
                return;
            }

            // Poste en diagonal: una cota con la altura (o distancia) de sus dos puntas, por fuera del marco.
            double tolPiece = 8f * density / (sc * viewK);
            GapDimensions.Gap dg = GapDimensions.diagonalAt(model, cmX, cmY, tolPiece);
            if (dg != null) {
                addGap(gl, dg);
                return;
            }

            GapDimensions.Gap bestC = null;
            double bestDist = Double.MAX_VALUE;
            double bestArea = Double.MAX_VALUE;
            for (GapDimensions.Gap cand : cands) {
                double d = cand.distanceToSpace(cmX, cmY);
                double area = (cand.sHi - cand.sLo) * (cand.oHi - cand.oLo);
                if (d < bestDist - 1e-9 || (Math.abs(d - bestDist) <= 1e-9 && area < bestArea)) {
                    bestDist = d;
                    bestArea = area;
                    bestC = cand;
                }
            }
            // Tocar el marco (y no el interior de un espacio) agrega la cota de medida exterior.
            if (bestC == null || bestDist > 1e-9) {
                // Hexagono / octagono: tocar una pieza del marco agrega el largo de esa arista; si ya estaba, la
                // medida exterior de ese lado.
                int edge = GapDimensions.polygonEdgeAt(model, cmX, cmY, 10f * density / (sc * viewK));
                GapDimensions.Gap eg = edge >= 0 ? GapDimensions.polygonEdgeGap(model, edge) : null;
                if (eg != null) {
                    boolean have = false;
                    for (GapDimensions.Gap o : gl) {
                        if (o.sameSpace(eg)) have = true;
                    }
                    if (!have) {
                        addGap(gl, eg);
                        return;
                    }
                }
                int side = frameSideAt(cmX, cmY, 10f * density / (sc * viewK));
                if (side >= 0) {
                    addGap(gl, GapDimensions.exteriorFor(model, side));
                    return;
                }
            }
            if (cands.isEmpty()) {
                Toast.makeText(getContext(), "Esta hoja no tiene espacios entre postes para acotar; toca el marco "
                        + "para sus medidas exteriores", Toast.LENGTH_SHORT).show();
                return;
            }
            if (bestC == null || bestDist * sc * viewK > 30f * density) {
                Toast.makeText(getContext(), "Toca dentro de un espacio entre dos postes", Toast.LENGTH_SHORT).show();
                return;
            }
            boolean center = (mode == MODE_ADD_CENTER);
            addGap(gl, bestC.withKind(center).placedAt(bestC.alongAxis(cmX, cmY)));
        }
    }
}
