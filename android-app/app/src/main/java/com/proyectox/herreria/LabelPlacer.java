package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;

/**
 * Coloca una sola etiqueta por pieza sobre su eje, evitando que dos etiquetas
 * queden encimadas (por ejemplo, en la X o en la cruz donde las piezas se cruzan al centro).
 * Trabaja en cualquier unidad 2D (pantalla, puntos de PDF, cm) siempre que minDist use la misma.
 */
public final class LabelPlacer {

    private LabelPlacer() {
    }

    private static final double[] T_CANDIDATES = {0.5, 0.36, 0.64, 0.24, 0.76, 0.16, 0.84};

    /**
     * @param segs    por pieza: {x1, y1, x2, y2}
     * @param minDist distancia minima entre centros de etiquetas
     * @param fixed   puntos ya ocupados (opcional)
     * @return por pieza: {x, y}
     */
    public static double[][] place(double[][] segs, double minDist, List<double[]> fixed) {
        double[][] out = new double[segs.length][2];
        List<double[]> placed = new ArrayList<>();
        if (fixed != null) placed.addAll(fixed);

        for (int i = 0; i < segs.length; i++) {
            double[] s = segs[i];
            double[] best = null;
            double bestMin = -1.0;
            boolean ok = false;
            for (double t : T_CANDIDATES) {
                double x = s[0] + (s[2] - s[0]) * t;
                double y = s[1] + (s[3] - s[1]) * t;
                double md = minDistTo(placed, x, y);
                if (md >= minDist) {
                    best = new double[]{x, y};
                    ok = true;
                    break;
                }
                if (md > bestMin) {
                    bestMin = md;
                    best = new double[]{x, y};
                }
            }
            if (best == null) best = new double[]{(s[0] + s[2]) * 0.5, (s[1] + s[3]) * 0.5};
            out[i] = best;
            placed.add(best);
        }
        return out;
    }

    private static double minDistTo(List<double[]> pts, double x, double y) {
        double md = Double.MAX_VALUE;
        for (double[] p : pts) {
            double d = Math.hypot(p[0] - x, p[1] - y);
            if (d < md) md = d;
        }
        return md;
    }
}


