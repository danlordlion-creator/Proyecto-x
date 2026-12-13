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

        TextView title = new TextView(ctx);
        title.setText("EDITOR DE COTAS (así saldrá en el PDF de taller)");
        title.setTextColor(Color.parseColor("#F8FAFC"));
        title.setTextSize(13f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);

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
            String what;
            if (view.mode == MODE_DELETE) {
                what = "Toca el número rojo de la cota que quieras quitar.";
            } else if (view.mode == MODE_ADD_CLEAR) {
                what = "Toca el espacio entre dos postes para agregar su cota de LUZ (entre caras). "
                        + "Toca el marco (arriba/abajo = ancho, lados = alto) para la cota EXTERIOR.";
            } else {
                what = "Toca el espacio entre dos postes para agregar su cota de CENTRO A CENTRO. "
                        + "Toca el marco (arriba/abajo = ancho, lados = alto) para la cota EXTERIOR.";
            }
            hint.setText(String.format(Locale.US, "Cotas: %d  ·  %s", view.gaps.size(), what));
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
        bUndo.setOnClickListener(v -> view.undo());
        bReset.setOnClickListener(v -> view.resetToAuto());
        bCancel.setOnClickListener(v -> dlg.dismiss());
        bOk.setOnClickListener(v -> {
            List<GapDimensions.Gap> out = view.snapshot();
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
        Button b = plainButton(ctx, text, "#F59E0B", "#0F172A");
        return b;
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
        final List<GapDimensions.Gap> auto;
        final List<GapDimensions.Gap> candidates;
        List<GapDimensions.Gap> gaps = new ArrayList<>();
        final List<List<GapDimensions.Gap>> history = new ArrayList<>();
        int mode = MODE_DELETE;
        Runnable onChanged;

        private final Paint boxFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint boxStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgeText = new Paint(Paint.ANTI_ALIAS_FLAG);

        // transformacion vista <- coordenadas del PDF (pt)
        private float viewK = 1f;
        private float viewOx = 0f;
        private float viewOy = 0f;
        // transformacion del dibujo: pt = cx + cm * sc
        private float[] tf = new float[]{1f, 0f, 0f};

        private float downX, downY;

        EditorView(Context ctx, ProjectModel m, List<GapDimensions.Gap> autoGaps) {
            super(ctx);
            this.model = m;
            this.auto = new ArrayList<>();
            if (autoGaps != null) {
                for (GapDimensions.Gap g : autoGaps) auto.add(g.copy());
            }
            this.candidates = GapDimensions.computeCandidates(m);
            for (GapDimensions.Gap g : auto) gaps.add(g.copy());

            boxFill.setColor(Color.WHITE);
            boxFill.setStyle(Paint.Style.FILL);
            boxStroke.setColor(Color.BLACK);
            boxStroke.setStyle(Paint.Style.STROKE);
            boxStroke.setStrokeWidth(1.2f);
            badge.setColor(Color.parseColor("#DC2626"));
            badge.setStyle(Paint.Style.FILL);
            badgeText.setColor(Color.WHITE);
            badgeText.setTextAlign(Paint.Align.CENTER);
            badgeText.setFakeBoldText(true);
        }

        List<GapDimensions.Gap> snapshot() {
            List<GapDimensions.Gap> out = new ArrayList<>();
            for (GapDimensions.Gap g : gaps) out.add(g.copy());
            return out;
        }

        private void pushHistory() {
            history.add(snapshot());
            if (history.size() > 60) history.remove(0);
        }

        void undo() {
            if (history.isEmpty()) {
                Toast.makeText(getContext(), "No hay nada que deshacer", Toast.LENGTH_SHORT).show();
                return;
            }
            gaps = history.remove(history.size() - 1);
            changed();
        }

        void resetToAuto() {
            pushHistory();
            gaps = new ArrayList<>();
            for (GapDimensions.Gap g : auto) gaps.add(g.copy());
            changed();
        }

        private void changed() {
            if (onChanged != null) onChanged.run();
            invalidate();
        }

        /** Punto medio de una cota en pt del PDF (la exterior se mide en su linea, afuera del marco). */
        private float[] midPt(GapDimensions.Gap g) {
            if (g.exterior) {
                float[] dl = PdfDesignPainter.exteriorLine(g, tf);
                return new float[]{(dl[0] + dl[2]) / 2f, (dl[1] + dl[3]) / 2f};
            }
            return new float[]{tf[1] + (float) g.midX() * tf[0], tf[2] - (float) g.midY() * tf[0]};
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

        private void addExterior(int side) {
            double[] bb = PdfDesignPainter.outerBounds(model);
            GapDimensions.Gap fresh = GapDimensions.Gap.exteriorGap(bb[0], bb[1], bb[2], bb[3], side);
            pushHistory();
            for (int i = gaps.size() - 1; i >= 0; i--) {
                if (gaps.get(i).sameSpace(fresh)) gaps.remove(i);
            }
            gaps.add(fresh);
            changed();
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            final float boxW = BlueprintPdfExporter.DRAW_R - BlueprintPdfExporter.DRAW_L;
            final float boxH = BlueprintPdfExporter.DRAW_B - BlueprintPdfExporter.DRAW_T;
            final float w = getWidth();
            final float h = getHeight();
            if (w <= 0 || h <= 0) return;
            viewK = Math.min(w / boxW, h / boxH);
            viewOx = (w - boxW * viewK) / 2f;
            viewOy = (h - boxH * viewK) / 2f;

            c.save();
            c.translate(viewOx, viewOy);
            c.scale(viewK, viewK);
            c.translate(-BlueprintPdfExporter.DRAW_L, -BlueprintPdfExporter.DRAW_T);

            final float L = BlueprintPdfExporter.DRAW_L;
            final float T = BlueprintPdfExporter.DRAW_T;
            final float R = BlueprintPdfExporter.DRAW_R;
            final float B = BlueprintPdfExporter.DRAW_B;
            c.drawRect(L, T, R, B, boxFill);
            float pad = BlueprintPdfExporter.designPad(model, gaps);
            tf = PdfDesignPainter.drawDesign(c, model, L, T, R, B, pad, true);
            PdfDesignPainter.drawGapDims(c, model, gaps, tf, L, T, R, B);
            c.drawRect(L, T, R, B, boxStroke);

            // Numeros rojos en el espacio de cada cota (para tocarlos y eliminar).
            float r = 5.2f;
            badgeText.setTextSize(6.6f);
            for (int i = 0; i < gaps.size(); i++) {
                GapDimensions.Gap g = gaps.get(i);
                float[] mid = midPt(g);
                float bx = mid[0];
                float by = mid[1];
                c.drawCircle(bx, by, r, badge);
                c.drawText(String.valueOf(i + 1), bx, by + 2.3f, badgeText);
            }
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
            // pantalla -> pt del PDF
            float px = (x - viewOx) / viewK + BlueprintPdfExporter.DRAW_L;
            float py = (y - viewOy) / viewK + BlueprintPdfExporter.DRAW_T;
            float sc = tf[0];
            if (sc <= 0f) return;
            double cmX = (px - tf[1]) / sc;
            double cmY = (tf[2] - py) / sc;
            float density = getResources().getDisplayMetrics().density;

            if (mode == MODE_DELETE) {
                int best = -1;
                double bestD = Double.MAX_VALUE;
                for (int i = 0; i < gaps.size(); i++) {
                    GapDimensions.Gap g = gaps.get(i);
                    float[] mp = midPt(g);
                    double d = Math.hypot(px - mp[0], py - mp[1]) * viewK; // en px de pantalla
                    if (d < bestD) {
                        bestD = d;
                        best = i;
                    }
                }
                if (best >= 0 && bestD <= 34f * density) {
                    pushHistory();
                    gaps.remove(best);
                    changed();
                } else {
                    Toast.makeText(getContext(), "Toca el número rojo de la cota que quieras quitar",
                            Toast.LENGTH_SHORT).show();
                }
                return;
            }

            GapDimensions.Gap bestC = null;
            double bestDist = Double.MAX_VALUE;
            double bestArea = Double.MAX_VALUE;
            for (GapDimensions.Gap cand : candidates) {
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
                int side = frameSideAt(cmX, cmY, 10f * density / (sc * viewK));
                if (side >= 0) {
                    addExterior(side);
                    return;
                }
            }
            if (candidates.isEmpty()) {
                Toast.makeText(getContext(), "Este diseño no tiene espacios entre postes para acotar",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            if (bestC == null || bestDist * sc * viewK > 30f * density) {
                Toast.makeText(getContext(), "Toca dentro de un espacio entre dos postes",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            boolean center = (mode == MODE_ADD_CENTER);
            GapDimensions.Gap fresh = bestC.withKind(center).placedAt(bestC.alongAxis(cmX, cmY));

            pushHistory();
            // Si ya habia una cota del mismo tipo en ese mismo espacio, se mueve a donde se toco.
            for (int i = gaps.size() - 1; i >= 0; i--) {
                if (gaps.get(i).sameSpace(fresh)) gaps.remove(i);
            }
            gaps.add(fresh);
            changed();
        }
    }
}


