package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Escalera recta con zancas laterales: dos zancas inclinadas (canal en C o PTR de 6" o mas), una a cada lado, y los
 * peldaños de angulo (el mismo peldaño que se edita en la vista, como en la helicoidal) por dentro, entre las zancas.
 *
 * Medidas de la escalera de lado (X = hacia donde sube, desde el frente del primer peldaño; Z = altura desde el piso):
 * el peldaño k (1..n) tiene su cara de arriba a Z = k * sube y su frente a X = (k - 1) * avance, con
 * avance = sube / tan(inclinacion). La linea de centro de cada zanca pasa por el centro de todos los peldaños; la zanca
 * se corta a plomo contra el piso (horizontal), al frente del primer peldaño (vertical), atras del ultimo peldaño
 * (vertical) y a nivel de la cara del ultimo peldaño (horizontal).
 */
final class StraightStair {

    private StraightStair() {
    }

    /** Limites de la inclinacion de la escalera (grados). */
    static final double ANGLE_MIN = 17.0;
    static final double ANGLE_MAX = 45.0;
    /** Limites de lo que sube cada escalon (cm). */
    static final double RISE_MIN = 16.0;
    static final double RISE_MAX = 22.0;
    /** Fondo del peldaño (huella) minimo (cm). */
    static final double TREAD_MIN = 20.0;
    /** Ancho minimo de la escalera (cm). */
    static final double WIDTH_MIN = 50.0;

    static final class Data {
        int n;
        double H, rise, going, angleDeg, tanA;
        /** Ancho total (afuera de las zancas), largo del peldaño (entre zancas) y fondo del peldaño. */
        double W, stepLen, stepDepth;
        /** Alto (vertical) de la orilla del peldaño: el ala del angulo. */
        double stepEdge;
        /** Zanca: peralte, ala, espesor (cm); canal en C y si el alma va por fuera. */
        double h, b, t;
        boolean channel, webOut;
        /** Contorno de la zanca visto de lado {X, Z} (antihorario) y largo de material (a lo largo de su eje). */
        double[][] poly;
        double stringerLen;
        /** Linea de centro de la zanca: Z = zc0 + X * tanA; mitad del alto vertical de la zanca. */
        double zc0, hv;
        /** Largo horizontal total (del frente del primer peldaño a la parte de atras del ultimo). */
        double run;
        /** Peralte minimo para que la zanca cubra todo el peldaño (cm); 0 si ya lo cubre. */
        double needH;
        /** Cortes de la zanca (descripcion para la lista y el PDF). */
        String cutDesc = "";

        /** Frente (X) del peldaño k (1..n). */
        double stepX(int k) {
            return (k - 1) * going;
        }

        /** Cara de arriba (Z) del peldaño k (1..n). */
        double stepZ(int k) {
            return k * rise;
        }

        double topZ(double x) {
            return zc0 + x * tanA + hv;
        }

        double botZ(double x) {
            return zc0 + x * tanA - hv;
        }
    }

    /** Peldaños: cuantos y cuanto sube cada uno, para que el ultimo quede justo a la altura de la escalera. */
    static int stepCount(double height, double riseWanted) {
        double r0 = Math.max(RISE_MIN, Math.min(RISE_MAX, riseWanted));
        int n = Math.max(1, (int) Math.round(height / r0));
        while (n > 1 && height / n < RISE_MIN - 1e-9) n--;
        while (height / n > RISE_MAX + 1e-9) n++;
        return n;
    }

    /**
     * Calcula la escalera completa (los peldaños ya estan dibujados por GeometryEngine: m.helSteps, m.helRiseCm,
     * fondo y largo del peldaño, alto del ala).
     */
    static Data compute(ProjectModel m, double stepLen, double stepDepth, double stepEdge) {
        Data d = new Data();
        d.n = Math.max(1, m.helSteps);
        d.rise = m.helRiseCm;
        d.H = d.n * d.rise;
        d.angleDeg = Math.max(ANGLE_MIN, Math.min(ANGLE_MAX, m.stairAngleDeg));
        d.tanA = Math.tan(Math.toRadians(d.angleDeg));
        d.going = d.rise / d.tanA;
        d.W = m.stairWidthCm;
        d.stepLen = stepLen;
        d.stepDepth = stepDepth;
        d.stepEdge = stepEdge;
        d.h = Math.max(2.0, m.stringerSideAIn * 2.54);
        d.b = Math.max(1.0, m.stringerSideBIn * 2.54);
        d.t = Math.max(0.05, m.stringerThickMm / 10.0);
        d.channel = m.stringerChannel;
        d.webOut = m.stringerWebOut;
        double cosA = Math.cos(Math.toRadians(d.angleDeg));
        d.hv = (d.h / 2.0) / cosA;
        // Centro del peldaño 1: a la mitad de su fondo y a la mitad del alto de su orilla.
        double cx1 = d.stepDepth / 2.0;
        double cz1 = d.rise - d.stepEdge / 2.0;
        d.zc0 = cz1 - cx1 * d.tanA;
        d.run = d.stepX(d.n) + d.stepDepth;
        // Lo que tiene que cubrir la zanca arriba y abajo de su eje: la esquina de adelante-arriba y la de
        // atras-abajo del peldaño.
        double need = (d.stepDepth * d.tanA + d.stepEdge) * cosA;
        d.needH = need > d.h + 0.05 ? need : 0.0;

        // Contorno: franja de la zanca recortada por el piso, el frente, la parte de atras y el nivel de arriba.
        double x0 = 0.0;
        double x1 = d.run;
        double zTop = d.H;
        double big = 1e4;
        List<double[]> poly = new ArrayList<>();
        poly.add(new double[]{-big, d.botZ(-big)});
        poly.add(new double[]{big, d.botZ(big)});
        poly.add(new double[]{big, d.topZ(big)});
        poly.add(new double[]{-big, d.topZ(-big)});
        poly = clip(poly, 0, 1, 0.0);      // Z >= 0 (piso)
        poly = clip(poly, 1, 0, x0);       // X >= frente del primer peldaño
        poly = clip(poly, 2, 0, x1);       // X <= atras del ultimo peldaño
        poly = clip(poly, 3, 1, zTop);     // Z <= cara del ultimo peldaño
        d.poly = poly.toArray(new double[0][]);
        // Largo de material: lo que mide la pieza a lo largo de su eje.
        double ux = cosA;
        double uz = Math.sin(Math.toRadians(d.angleDeg));
        double lo = Double.MAX_VALUE;
        double hi = -Double.MAX_VALUE;
        for (double[] p : d.poly) {
            double s = p[0] * ux + p[1] * uz;
            lo = Math.min(lo, s);
            hi = Math.max(hi, s);
        }
        d.stringerLen = d.poly.length >= 3 ? hi - lo : 0.0;
        double a = d.angleDeg;
        d.cutDesc = String.format(Locale.US,
                "Abajo: corte a nivel del piso (%.1f° tubo / %.1f° tronz.) y corte a plomo al frente del primer peldaño "
                        + "(%.1f° tubo / %.1f° tronz.) | Arriba: corte a plomo atrás del último peldaño (%.1f° tubo / %.1f° tronz.) "
                        + "y corte a nivel de la cara del último peldaño (%.1f° tubo / %.1f° tronz.)",
                a, 90.0 - a, 90.0 - a, a, 90.0 - a, a, a, 90.0 - a);
        return d;
    }

    /**
     * Recorta un poligono con un semiplano: kind 0 = Z >= v, 1 = X >= v, 2 = X <= v, 3 = Z <= v. (axis = 0 para X,
     * 1 para Z; solo informativo.)
     */
    private static List<double[]> clip(List<double[]> in, int kind, int axis, double v) {
        List<double[]> out = new ArrayList<>();
        int n = in.size();
        for (int i = 0; i < n; i++) {
            double[] a = in.get(i);
            double[] b = in.get((i + 1) % n);
            double fa = side(kind, a, v);
            double fb = side(kind, b, v);
            if (fa >= 0) out.add(a);
            if ((fa >= 0) != (fb >= 0)) {
                double t = fa / (fa - fb);
                out.add(new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t});
            }
        }
        return out;
    }

    private static double side(int kind, double[] p, double v) {
        switch (kind) {
            case 0: return p[1] - v;
            case 1: return p[0] - v;
            case 2: return v - p[0];
            default: return v - p[1];
        }
    }

    /** Descripcion corta del material de las zancas. */
    static String stringerName(ProjectModel m) {
        String n = m.stringerProfileName == null || m.stringerProfileName.isEmpty() ? "Zanca" : m.stringerProfileName;
        String g = m.stringerGauge == null ? "" : m.stringerGauge;
        return g.isEmpty() ? n : n + " (" + g + ")";
    }

    /** Las dos zancas en la lista de cortes. */
    static void addCutRows(ProjectModel m, Data d) {
        if (d == null || d.stringerLen <= 0.0) return;
        String side = d.channel
                ? (d.webOut ? "canal en C con la cara larga (alma) por fuera y las alas (cara corta) arriba y abajo"
                : "canal en C con la cara larga (alma) por dentro y las alas (cara corta) arriba y abajo")
                : "PTR con la cara corta arriba";
        String desc = String.format(Locale.US, "Zanca (una de cada lado): %s, inclinada %.1f° | %s",
                side, d.angleDeg, d.cutDesc);
        ProjectModel.CutPiece z = new ProjectModel.CutPiece("Zanca", m.stringerProfileName, 2, d.stringerLen, desc,
                0, 0, 0, 0);
        z.number = 1;
        z.label = "Z1";
        m.cutList.add(z);
    }

    /** Resumen de la escalera (renglon de datos). */
    static String summary(ProjectModel m, Data d) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US,
                "Escalera recta | %d peldaños, cada uno sube %s y avanza %s | Inclinación %.0f° | Altura %s | "
                        + "Largo en planta %s | Ancho %s (peldaño %s x %s de fondo) | Zancas: %s de %s",
                d.n, len(m, d.rise), len(m, d.going), d.angleDeg, len(m, d.H), len(m, d.run), len(m, d.W),
                len(m, d.stepLen), len(m, d.stepDepth), stringerName(m), len(m, d.stringerLen)));
        if (d.needH > 0.0) {
            sb.append(String.format(Locale.US,
                    " | AVISO: la zanca de %s de peralte no cubre todo el peldaño; se ocupa una de %s o más "
                            + "(o un peldaño de menos fondo, o menos inclinación)",
                    len(m, d.h), len(m, d.needH)));
        }
        return sb.toString();
    }

    static String len(ProjectModel m, double cm) {
        return LocalizationHelper.formatShortLength(cm, m.unitSystem);
    }
}
