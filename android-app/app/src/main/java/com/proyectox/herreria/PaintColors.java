package com.proyectox.herreria;

import java.util.Locale;

/**
 * Colores de pintura por seccion (negro, blanco, beige y despues la paleta basica) y su costo: litros x precio por
 * litro, tal como lo indique el herrero (no se calcula cuanta pintura se usa). Java puro.
 */
final class PaintColors {

    private PaintColors() {
    }

    /** Nombre y color (para la vista 3D y la lista). El indice 0 = sin pintura (colores de siempre). */
    static final String[] NAMES = {
            "Sin pintura", "Negro", "Blanco", "Beige", "Gris", "Plata", "Rojo", "Naranja", "Amarillo",
            "Verde", "Azul", "Morado", "Rosa", "Café"};
    static final int[] RGB = {
            0, 0xFF1F1F1F, 0xFFF2F2F2, 0xFFD9C7A3, 0xFF8A8F98, 0xFFC0C4CA, 0xFFC62828, 0xFFEF6C00, 0xFFF9C80E,
            0xFF2E7D32, 0xFF1565C0, 0xFF6A1B9A, 0xFFEC407A, 0xFF6D4C41};

    /** Secciones: titulo y si aplica al diseño actual. */
    static final String[] SECTIONS = {
            "Marco", "Interior", "Poste central", "Postes de unión", "Postes del pasamanos", "Barandas inclinadas", "Pasamanos"};

    static int color(int idx) {
        return (idx > 0 && idx < RGB.length) ? RGB[idx] : 0;
    }

    /** {color, litros, precio por litro} de la seccion s. */
    static double[] of(ProjectModel m, int s) {
        switch (s) {
            case 0: return new double[]{m.paintFrameColor, m.paintFrameLiters, m.paintFramePrice};
            case 1: return new double[]{m.paintInfillColor, m.paintInfillLiters, m.paintInfillPrice};
            case 2: return new double[]{m.paintPoleColor, m.paintPoleLiters, m.paintPolePrice};
            case 3: return new double[]{m.paintLinkColor, m.paintLinkLiters, m.paintLinkPrice};
            case 4: return new double[]{m.paintPostColor, m.paintPostLiters, m.paintPostPrice};
            case 5: return new double[]{m.paintBarColor, m.paintBarLiters, m.paintBarPrice};
            default: return new double[]{m.paintHandColor, m.paintHandLiters, m.paintHandPrice};
        }
    }

    /** true si la seccion existe en el diseño actual. */
    static boolean applies(ProjectModel m, int s) {
        if (s <= 1) return true;
        if (m.shape.isStraightStair()) {
            // Escalera recta: postes, barandas y pasamanos del barandal (no hay poste central ni postes de union).
            StraightStair.Data sd = m.straightData;
            boolean rail = sd != null && !sd.railSides.isEmpty();
            if (s == 4) return rail && sd.railStyle != 1;
            if (s == 5) return rail && m.helRailBars > 0;
            if (s == 6) return rail && sd.railStyle != 3; // sin pasamanos: no se pinta pasamanos
            return false;
        }
        if (!m.shape.isHelical()) return false;
        HelicalRail.Data d = m.helRailData;
        if (s == 2) return true;
        if (s == 3) return d != null && d.linkOn;
        if (s == 5) return d != null && d.railOn && d.barRows > 0;
        // Esquina rolada: los postes son del mismo material y color que el pasamanos.
        if (s == 4) return d != null && d.railOn && d.style != 1;
        if (s == 6) return d != null && d.railOn && !d.noHand; // sin pasamanos: no se pinta pasamanos
        return d != null && d.railOn;
    }

    /** Suma la pintura de las secciones que aplican y arma su detalle. */
    static void compute(ProjectModel m) {
        double total = 0.0;
        StringBuilder sb = new StringBuilder();
        for (int s = 0; s < SECTIONS.length; s++) {
            if (!applies(m, s)) continue;
            double[] v = of(m, s);
            int c = (int) v[0];
            if (c <= 0 || c >= NAMES.length) continue;
            double cost = Math.max(0.0, v[1]) * Math.max(0.0, v[2]);
            total += cost;
            if (sb.length() > 0) sb.append(" | ");
            sb.append(String.format(Locale.US, "%s: %s, %.2f L", SECTIONS[s], NAMES[c], Math.max(0.0, v[1])));
        }
        m.paintColorsCost = total;
        m.paintSummary = sb.toString();
    }
}
