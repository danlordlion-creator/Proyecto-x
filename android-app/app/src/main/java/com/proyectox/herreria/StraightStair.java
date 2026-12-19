package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Escalera recta: peldaños de angulo (el mismo peldaño que se edita en la vista, como en la helicoidal) sobre zancas
 * de canal en C o PTR de 6" o mas. Cuatro acomodos (ProjectModel.ShapeType.straightLayout()):
 * 0 = dos zancas laterales con los peldaños por dentro; 1 = una zanca al centro por debajo de los peldaños con un
 * triangulo del mismo material bajo cada peldaño (da el nivel); 2 = los peldaños encima de dos zancas, con un
 * triangulo sobre cada zanca bajo cada peldaño; 3 = zanca central quebrada: vertical desde el piso, inclinada y
 * horizontal atras del ultimo peldaño (tambien con triangulos).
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
        /** Acomodo (ver arriba). */
        int layout;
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
        /** Postes, placas y barandal (para la vista 3D y los PDF). */
        final List<Solid> solids = new ArrayList<>();
        final List<Sweep> sweeps = new ArrayList<>();
        /** Compras de los postes y del barandal. */
        final List<HelicalRail.Stock> stocks = new ArrayList<>();
        /** Filas de la lista de cortes de postes, placas y barandal. */
        final List<ProjectModel.CutPiece> rows = new ArrayList<>();
        /** Postes de anclaje: centro (avance) de cada uno por lado, y cuantos caben como maximo por lado. */
        final List<double[]> anchorInfo = new ArrayList<>();
        int anchorMax = 1;
        /** Postes verticales del pincel: {lado, peldaño} de cada uno. */
        final List<int[]> vpostInfo = new ArrayList<>();
        /** Barandal: lados, altura del pasamanos (de la cara del peldaño a la parte de arriba) y tipo. */
        final List<Integer> railSides = new ArrayList<>();
        double railH;
        int railStyle;
        String railInfo = "";
        /** Zancas y triangulos (piezas vistas de lado, convexas) para la vista 3D y los PDF. */
        final List<Beam> beams = new ArrayList<>();
        /** Largos de material de zancas y triangulos (para la compra). */
        final List<Double> beamStock = new ArrayList<>();
        /** Postes horizontales a la pared: {lado, peldaño}. */
        final List<int[]> hpostInfo = new ArrayList<>();
        /** Triangulos: cuantos, largo de arriba y alto al frente del de un peldaño de en medio. */
        int triCount;
        double triLen, triFront;
        /** Zanca quebrada: largo de la parte vertical y de la horizontal (por la cara de afuera). */
        double bentV, bentH;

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

        /** Cara de abajo del peldaño k (lo mas bajo del marco de angulo). */
        double stepUnder(int k) {
            return stepZ(k) - stepEdge;
        }

        /** Zanca(s) al centro (1 y 3) o a los lados (0 y 2). */
        boolean central() {
            return layout == 1 || layout == 3;
        }

        /** Los peldaños van encima de las zancas (1, 2 y 3). */
        boolean onTop() {
            return layout != 0;
        }

        /** Donde asientan los postes del barandal y de donde se miden las barandas (en el avance X). */
        double railBase(double x) {
            return onTop() ? rise + (x - stepDepth / 2.0) * tanA : topZ(x);
        }
    }

    /** Zanca o triangulo visto de lado (contorno convexo {avance, altura}) y de y0 a y1 a lo ancho. */
    static final class Beam {
        static final int STRINGER = 0, TRIANGLE = 1;
        int kind;
        double[][] poly;
        double y0, y1;
        /** Canal en C: -1 = alma en y0, 1 = alma en y1; 0 = PTR. */
        int web;
        /** Direccion del eje de la pieza (grados): las alas del canal van por las orillas paralelas a ella. */
        double axisDeg;
    }

    /** Grupo del pincel (CustomStroke.cubeFace) de los postes verticales de la escalera recta. */
    static final int STROKE_VPOST = 10;
    /** Grupo del pincel de los postes horizontales a la pared (linea horizontal). */
    static final int STROKE_HPOST = 11;
    /** Tipos de pasamanos de la escalera recta (sin espiral). */
    static final String[] HAND_STYLES = {
            "Pasamanos recto inclinado (sigue la escalera)",
            "Pasamanos escalonado con esquina rolada (poste y pasamanos de una pieza)",
            "Pasamanos escalonado con esquinas cuadradas (cortes a 45°)"};
    /** Placa al pie de los postes que llegan al piso: sobresale esto a cada lado del poste (cm). */
    static final double PLATE_OVER_CM = 5.08;

    static final int K_ANCHOR = 1, K_VPOST = 2, K_RPOST = 3, K_PLATE = 4, K_HAND = 5, K_BAR = 6, K_HPOST = 7;

    /**
     * Pieza recta vista de lado: contorno {avance, altura} y de x0 a x1 a lo ancho de la escalera (x = 0 al centro,
     * izquierda negativa). Para borrar con "Borrar": lado, numero y grupo del pincel.
     */
    static final class Solid {
        int kind;
        int side;
        double[][] side2;
        double x0, x1;
        int num;
        int stroke = -1;
        int member = -1;
    }

    /** Pieza barrida (pasamanos y barandas): puntos {x, avance, altura} del eje, seccion w (a lo ancho) x v. */
    static final class Sweep {
        int kind;
        int side;
        final List<double[]> pts = new ArrayList<>();
        double w, v, bend;
        boolean round;
    }

    /** Lados de una opcion (1 = izquierdo, 2 = derecho, 3 = los dos): -1 / 1. */
    static int[] sidesOf(int opt) {
        if (opt == 1) return new int[]{-1};
        if (opt == 2) return new int[]{1};
        if (opt == 3) return new int[]{-1, 1};
        return new int[0];
    }

    static String sideName(int s) {
        return s < 0 ? "izquierdo" : s > 0 ? "derecho" : "centro";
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
        d.layout = m.shape.straightLayout();
        double cosA = Math.cos(Math.toRadians(d.angleDeg));
        d.hv = (d.h / 2.0) / cosA;
        d.run = d.stepX(d.n) + d.stepDepth;
        if (d.layout == 0) {
            buildSide(m, d, cosA);
        } else {
            buildOnTop(m, d, cosA);
        }
        addAnchors(m, d);
        addVerticalPosts(m, d);
        addHorizontalPosts(m, d);
        addRail(m, d);
        return d;
    }

    /** Zancas laterales (acomodo 0): la linea de centro pasa por el centro de todos los peldaños. */
    private static void buildSide(ProjectModel m, Data d, double cosA) {
        // Centro del peldaño 1: a la mitad de su fondo y a la mitad del alto de su orilla.
        double cx1 = d.stepDepth / 2.0;
        double cz1 = d.rise - d.stepEdge / 2.0;
        d.zc0 = cz1 - cx1 * d.tanA;
        // Lo que tiene que cubrir la zanca arriba y abajo de su eje: la esquina de adelante-arriba y la de
        // atras-abajo del peldaño.
        double need = (d.stepDepth * d.tanA + d.stepEdge) * cosA;
        d.needH = need > d.h + 0.05 ? need : 0.0;

        // Contorno: franja de la zanca recortada por el piso, el frente, la parte de atras y el nivel de arriba.
        double big = 1e4;
        List<double[]> poly = new ArrayList<>();
        poly.add(new double[]{-big, d.botZ(-big)});
        poly.add(new double[]{big, d.botZ(big)});
        poly.add(new double[]{big, d.topZ(big)});
        poly.add(new double[]{-big, d.topZ(-big)});
        poly = clip(poly, 0, 1, 0.0);      // Z >= 0 (piso)
        poly = clip(poly, 1, 0, 0.0);      // X >= frente del primer peldaño
        poly = clip(poly, 2, 0, d.run);    // X <= atras del ultimo peldaño
        poly = clip(poly, 3, 1, d.H);      // Z <= cara del ultimo peldaño
        d.poly = poly.toArray(new double[0][]);
        d.stringerLen = d.poly.length >= 3 ? axisLen(d.poly, d.angleDeg) : 0.0;
        double a = d.angleDeg;
        d.cutDesc = String.format(Locale.US,
                "Abajo: corte a nivel del piso (%.1f° tubo / %.1f° tronz.) y corte a plomo al frente del primer peldaño "
                        + "(%.1f° tubo / %.1f° tronz.) | Arriba: corte a plomo atrás del último peldaño (%.1f° tubo / %.1f° tronz.) "
                        + "y corte a nivel de la cara del último peldaño (%.1f° tubo / %.1f° tronz.)",
                a, 90.0 - a, 90.0 - a, a, 90.0 - a, a, a, 90.0 - a);
        if (d.stringerLen <= 0.0) return;
        for (int s = -1; s <= 1; s += 2) {
            Beam b = new Beam();
            b.kind = Beam.STRINGER;
            b.poly = d.poly;
            double out = s * d.W / 2.0;
            double in = s * (d.W / 2.0 - d.b);
            b.y0 = Math.min(out, in);
            b.y1 = Math.max(out, in);
            b.web = !d.channel ? 0 : (d.webOut == (s > 0) ? 1 : -1);
            b.axisDeg = d.angleDeg;
            d.beams.add(b);
            d.beamStock.add(d.stringerLen);
        }
        String side = d.channel
                ? (d.webOut ? "canal en C con la cara larga (alma) por fuera y las alas (cara corta) arriba y abajo"
                : "canal en C con la cara larga (alma) por dentro y las alas (cara corta) arriba y abajo")
                : "PTR con la cara corta arriba";
        addBeamRow(m, d, 2, d.stringerLen, String.format(Locale.US, "Zanca (una de cada lado): %s, inclinada %.1f° | %s",
                side, d.angleDeg, d.cutDesc));
    }

    /**
     * Acomodos 1, 2 y 3: la cara de arriba de la zanca inclinada pasa por la esquina de atras-abajo de cada peldaño
     * (ahi asienta el peldaño) y bajo cada peldaño va un triangulo del mismo material que da el nivel.
     */
    private static void buildOnTop(ProjectModel m, Data d, double cosA) {
        double hvFull = d.h / cosA;
        // Cara de arriba: T(x) = (x - fondo + avance) * tan - ala; pasa por (atras del peldaño k, abajo del peldaño k).
        double t0 = (d.going - d.stepDepth) * d.tanA - d.stepEdge;
        d.zc0 = t0 - d.hv;
        double a = d.angleDeg;
        double[] ys = d.central() ? new double[]{0.0} : new double[]{-1.0, 1.0};
        String what = d.channel ? "canal en C" : "PTR";
        // ---- Zanca (franja inclinada) ----
        double big = 1e4;
        List<double[]> band = new ArrayList<>();
        band.add(new double[]{-big, d.botZ(-big)});
        band.add(new double[]{big, d.botZ(big)});
        band.add(new double[]{big, d.topZ(big)});
        band.add(new double[]{-big, d.topZ(-big)});
        List<double[][]> pieces = new ArrayList<>(); // contornos de la zanca (1 pieza, o 3 en la quebrada)
        List<Double> axes = new ArrayList<>();
        String rowDesc;
        if (d.layout == 3 && bentFits(d, hvFull)) {
            // Zanca quebrada: vertical al frente (su cara de afuera en la parte de atras del 1er peldaño), inclinada
            // y horizontal atras del ultimo peldaño. Juntas a inglete.
            double xv = d.stepDepth;
            double zOut = topLine(d, xv);
            double zIc = topLine(d, xv + d.h) - hvFull;
            double zTop = d.stepUnder(d.n);
            double xi = d.run + (hvFull - d.h) / d.tanA;
            double tail = Math.max(m.stairTopTailCm, (xi - d.run) + 2.0);
            m.stairTopTailCm = tail;
            double[][] pv = {{xv, 0.0}, {xv + d.h, 0.0}, {xv + d.h, zIc}, {xv, zOut}};
            double[][] pi = {{xv + d.h, zIc}, {xi, zTop - d.h}, {d.run, zTop}, {xv, zOut}};
            double[][] ph = {{xi, zTop - d.h}, {d.run + tail, zTop - d.h}, {d.run + tail, zTop}, {d.run, zTop}};
            pieces.add(pv);
            axes.add(90.0);
            pieces.add(pi);
            axes.add(a);
            pieces.add(ph);
            axes.add(0.0);
            d.poly = pi;
            d.bentV = zOut;
            d.bentH = tail;
            double lv = zOut;
            double li = axisLen(pi, a);
            double lh = tail;
            d.stringerLen = li;
            String m1 = String.format(Locale.US, "%.1f° tubo / %.1f° tronz.", 45.0 + a / 2.0, 45.0 - a / 2.0);
            String m2 = String.format(Locale.US, "%.1f° tubo / %.1f° tronz.", 90.0 - a / 2.0, a / 2.0);
            String base = String.format(Locale.US, "Zanca central quebrada de %s (alma de lado, alas al frente y atrás)", what);
            addBeamRow(m, d, 1, lv, base + " | Parte vertical, del piso a la parte de atrás del 1er peldaño | Abajo: corte recto 90° "
                    + "sobre el piso | Arriba: inglete contra la parte inclinada (" + m1 + ")");
            addBeamRow(m, d, 1, li, base + String.format(Locale.US, " | Parte inclinada %.1f° | Abajo: inglete contra la parte vertical (%s) "
                    + "| Arriba: inglete contra la parte horizontal (%s) | Su cara de arriba toca la esquina de atrás de cada peldaño", a, m1, m2));
            addBeamRow(m, d, 1, lh, base + " | Parte horizontal (sigue " + len(m, tail) + " atrás del último peldaño) | Inglete contra la "
                    + "parte inclinada (" + m2 + ") | Punta: corte recto 90°");
            d.beamStock.add(lv);
            d.beamStock.add(li);
            d.beamStock.add(lh);
            rowDesc = null;
        } else {
            List<double[]> poly = clip(band, 0, 1, 0.0);
            poly = clip(poly, 1, 0, 0.0);
            poly = clip(poly, 2, 0, d.run);
            d.poly = poly.toArray(new double[0][]);
            d.stringerLen = d.poly.length >= 3 ? axisLen(d.poly, a) : 0.0;
            pieces.add(d.poly);
            axes.add(a);
            rowDesc = String.format(Locale.US, "%s de %s inclinada %.1f°, por debajo de los peldaños (su cara de arriba toca la "
                            + "esquina de atrás de cada peldaño) | Abajo: corte a nivel del piso (%.1f° tubo / %.1f° tronz.) | "
                            + "Arriba: corte a plomo atrás del último peldaño (%.1f° tubo / %.1f° tronz.)",
                    d.central() ? "Zanca central" : "Zanca (una de cada lado)", what, a, a, 90.0 - a, 90.0 - a, a);
            int qty = ys.length;
            addBeamRow(m, d, qty, d.stringerLen, rowDesc);
            for (int i = 0; i < qty; i++) d.beamStock.add(d.stringerLen);
        }
        d.cutDesc = rowDesc == null ? "" : rowDesc;
        for (double sy : ys) {
            double y0, y1;
            int web;
            if (sy == 0.0) {
                y0 = -d.b / 2.0;
                y1 = d.b / 2.0;
                web = d.channel ? -1 : 0;
            } else {
                double out = sy * d.W / 2.0;
                double in = sy * (d.W / 2.0 - d.b);
                y0 = Math.min(out, in);
                y1 = Math.max(out, in);
                web = !d.channel ? 0 : (d.webOut == (sy > 0) ? 1 : -1);
            }
            for (int i = 0; i < pieces.size(); i++) {
                Beam b = new Beam();
                b.kind = Beam.STRINGER;
                b.poly = pieces.get(i);
                b.y0 = y0;
                b.y1 = y1;
                b.web = web;
                b.axisDeg = axes.get(i);
                d.beams.add(b);
            }
            // ---- Triangulos: uno bajo cada peldaño, sobre la zanca ----
            for (int k = 1; k <= d.n; k++) {
                double[][] tp = bracket(d, k);
                if (tp == null) continue;
                Beam b = new Beam();
                b.kind = Beam.TRIANGLE;
                b.poly = tp;
                b.y0 = y0;
                b.y1 = y1;
                b.web = web;
                b.axisDeg = 0.0;
                d.beams.add(b);
            }
        }
        // Lista de cortes de los triangulos (agrupados por largo de arriba y alto al frente).
        List<double[]> g = new ArrayList<>(); // {largo, alto al frente, cantidad, de canal completo}
        for (int k = 1; k <= d.n; k++) {
            double[][] tp = bracket(d, k);
            if (tp == null) continue;
            double l = d.stepDepth;
            double hf = d.stepUnder(k) - minZAt(tp, d.stepX(k));
            double rl = Math.round(l * 10.0) / 10.0;
            double rh = Math.round(hf * 10.0) / 10.0;
            boolean found = false;
            for (double[] e : g) {
                if (Math.abs(e[0] - rl) < 0.05 && Math.abs(e[1] - rh) < 0.05) {
                    e[2] += ys.length;
                    found = true;
                    break;
                }
            }
            if (!found) g.add(new double[]{rl, rh, ys.length, hf < l * d.tanA - 0.05 ? 1 : 0});
            for (int i = 0; i < ys.length; i++) d.beamStock.add(l);
            d.triCount += ys.length;
        }
        int mid = Math.max(1, Math.min(d.n, (d.n + 1) / 2 + 1));
        double[][] tpm = bracket(d, mid);
        if (tpm != null) {
            d.triLen = d.stepDepth;
            d.triFront = d.stepUnder(mid) - minZAt(tpm, d.stepX(mid));
        }
        for (int i = 0; i < g.size(); i++) {
            double[] e = g.get(i);
            String cut = e[3] > 0.5
                    ? String.format(Locale.US, "tramo de %s de largo y %s de alto al frente; corte en diagonal (%.1f° tubo / %.1f° tronz.) "
                    + "desde la esquina de atrás-arriba, que asienta sobre la zanca; abajo al frente queda recto", len(m, e[0]),
                    len(m, e[1]), a, 90.0 - a)
                    : String.format(Locale.US, "tramo de %s de largo cortado en diagonal de la esquina de atrás-arriba a %s de alto al "
                    + "frente (%.1f° tubo / %.1f° tronz.)", len(m, e[0]), len(m, e[1]), a, 90.0 - a);
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Triángulos", m.stringerProfileName, (int) e[2], e[0],
                    "Triángulo bajo el peldaño (" + what + " de lado, la misma cara hacia afuera que la zanca): " + cut
                            + " | Arriba asienta el peldaño a nivel; el frente va a plomo", 0, 0, 0, 0);
            p.label = "T" + (i + 1);
            p.number = i + 1;
            d.rows.add(p);
        }
    }

    /** Cara de arriba de la zanca inclinada (acomodos 1 a 3) en el avance x. */
    private static double topLine(Data d, double x) {
        return (x - d.stepDepth + d.going) * d.tanA - d.stepEdge;
    }

    /** Zanca quebrada: cabe la parte vertical (la inclinada no llega al piso antes de la cara de atras). */
    private static boolean bentFits(Data d, double hvFull) {
        return topLine(d, d.stepDepth + d.h) - hvFull > 1.0 && d.n >= 2;
    }

    /**
     * Triangulo bajo el peldaño k: de la cara de abajo del peldaño (a nivel, todo su fondo) hasta la cara de arriba
     * de la zanca, sin pasar del alto del material ni del piso. En la zanca quebrada no hay zanca adelante de su
     * parte vertical. null = no hace falta.
     */
    private static double[][] bracket(Data d, int k) {
        double zu = d.stepUnder(k);
        double xf = d.stepX(k);
        double xb = xf + d.stepDepth;
        double xNo = d.layout == 3 && d.beams.size() > 0 && d.bentV > 0.0 ? d.stepDepth : -1e9;
        // Si los peldaños se enciman (fondo mayor que el avance), el triangulo no baja de la cara del peldaño de abajo.
        double below = k > 1 && d.stepDepth > d.going + 0.01 ? d.stepZ(k - 1) : -1e9;
        List<Double> xs = new ArrayList<>();
        xs.add(xf);
        xs.add(xb);
        double[] lv = {zu - d.h, 0.0, below};
        for (double v : lv) {
            double x = (v + d.stepEdge) / d.tanA + d.stepDepth - d.going;
            if (x > xf && x < xb) xs.add(x);
        }
        if (xNo > xf && xNo < xb) {
            xs.add(xNo - 1e-6);
            xs.add(xNo);
        }
        java.util.Collections.sort(xs);
        List<double[]> bottom = new ArrayList<>();
        for (double x : xs) {
            double bt = x >= xNo ? topLine(d, x) : -1e9;
            double z = Math.max(Math.max(Math.max(bt, zu - d.h), 0.0), below);
            bottom.add(new double[]{x, Math.min(z, zu)});
        }
        List<double[]> poly = new ArrayList<>();
        poly.add(new double[]{xf, zu});
        poly.add(new double[]{xb, zu});
        for (int i = bottom.size() - 1; i >= 0; i--) {
            double[] q = bottom.get(i);
            double[] last = poly.get(poly.size() - 1);
            if (Math.hypot(q[0] - last[0], q[1] - last[1]) < 0.05) continue;
            poly.add(q);
        }
        double[] first = poly.get(0);
        double[] last = poly.get(poly.size() - 1);
        if (Math.hypot(first[0] - last[0], first[1] - last[1]) < 0.05) poly.remove(poly.size() - 1);
        if (poly.size() < 3) return null;
        double area = 0.0;
        for (int i = 0; i < poly.size(); i++) {
            double[] p = poly.get(i);
            double[] q = poly.get((i + 1) % poly.size());
            area += p[0] * q[1] - q[0] * p[1];
        }
        if (Math.abs(area) / 2.0 < 2.0) return null;
        // Antihorario (como las zancas).
        if (area < 0) java.util.Collections.reverse(poly);
        return poly.toArray(new double[0][]);
    }

    /** Lo mas bajo de un contorno en el avance x (orilla izquierda del triangulo). */
    private static double minZAt(double[][] poly, double x) {
        double best = Double.MAX_VALUE;
        for (double[] q : poly) if (Math.abs(q[0] - x) < 1e-3) best = Math.min(best, q[1]);
        return best == Double.MAX_VALUE ? 0.0 : best;
    }

    /** Largo de una pieza a lo largo de su eje (grados). */
    private static double axisLen(double[][] poly, double deg) {
        double ux = Math.cos(Math.toRadians(deg));
        double uz = Math.sin(Math.toRadians(deg));
        double lo = Double.MAX_VALUE;
        double hi = -Double.MAX_VALUE;
        for (double[] p : poly) {
            double s = p[0] * ux + p[1] * uz;
            lo = Math.min(lo, s);
            hi = Math.max(hi, s);
        }
        return poly.length >= 3 ? hi - lo : 0.0;
    }

    private static void addBeamRow(ProjectModel m, Data d, int qty, double len, String desc) {
        int nb = countRows(d, "Zanca") + 1;
        ProjectModel.CutPiece z = new ProjectModel.CutPiece("Zanca", m.stringerProfileName, qty, len, desc, 0, 0, 0, 0);
        z.number = nb;
        z.label = "Z" + nb;
        d.rows.add(z);
    }

    /** Lo mas bajo de la zanca de ese lado en el avance x (para los postes que van por debajo); NaN = no hay zanca. */
    static double underZ(Data d, int side, double x) {
        double best = Double.NaN;
        for (Beam b : d.beams) {
            if (b.kind != Beam.STRINGER) continue;
            if (!d.central() && side != 0 && (b.y0 + b.y1) * side < 0) continue;
            double[][] p = b.poly;
            for (int i = 0; i < p.length; i++) {
                double[] a = p[i];
                double[] c = p[(i + 1) % p.length];
                if ((a[0] - x) * (c[0] - x) > 0 || Math.abs(c[0] - a[0]) < 1e-9) continue;
                double t = (x - a[0]) / (c[0] - a[0]);
                double z = a[1] + (c[1] - a[1]) * t;
                if (Double.isNaN(best) || z < best) best = z;
            }
        }
        return best;
    }

    /** A lo ancho: donde van los postes que bajan de la zanca (al ras de su cara interna, o al centro). */
    private static double[] postAcross(Data d, int s, double across) {
        if (d.central()) return new double[]{-across / 2.0, across / 2.0};
        double xi = s * (d.W / 2.0 - d.b);
        return new double[]{Math.min(xi, xi + s * across), Math.max(xi, xi + s * across)};
    }

    /** Lados de los postes de anclaje / verticales: en la zanca central solo uno (al centro). */
    private static int[] postSides(Data d, int[] sides) {
        if (sides.length == 0) return sides;
        return d.central() ? new int[]{0} : sides;
    }


    // ------------------------------------------------------------------
    // Postes de anclaje (bajo las zancas) y postes verticales (pincel)
    // ------------------------------------------------------------------

    /** Medidas de los postes de anclaje / verticales: {a lo ancho de la escalera, a lo largo (avance)}. */
    private static double[] postSize(ProjectModel m) {
        double a = Math.max(0.5, m.postSideAIn * 2.54);
        double b = Math.max(0.5, m.postSideBIn * 2.54);
        return new double[]{a, b};
    }

    private static double plateT(ProjectModel m) {
        return Math.max(0.3, m.plateThickCm);
    }

    private static void addPlate(Data d, int side, double xc, double xw, double X, double alongW, double t, int num) {
        Solid p = new Solid();
        p.kind = K_PLATE;
        p.side = side;
        double hx = alongW / 2.0 + PLATE_OVER_CM;
        p.side2 = new double[][]{{X - hx, 0.0}, {X + hx, 0.0}, {X + hx, t}, {X - hx, t}};
        p.x0 = xc - xw / 2.0 - PLATE_OVER_CM;
        p.x1 = xc + xw / 2.0 + PLATE_OVER_CM;
        p.num = num;
        d.solids.add(p);
    }

    /** Posiciones (avance del centro) de 'cnt' postes repartidos parejo del 2o peldaño al penultimo. */
    private static double[] spread(Data d, int cnt) {
        int ka = Math.min(2, d.n);
        int kb = Math.max(ka, d.n - 1);
        double xa = d.stepX(ka) + d.stepDepth / 2.0;
        double xb = d.stepX(kb) + d.stepDepth / 2.0;
        double[] out = new double[Math.max(1, cnt)];
        for (int i = 0; i < out.length; i++) out[i] = out.length == 1 ? xa : xa + i * (xb - xa) / (out.length - 1);
        return out;
    }

    private static void addAnchors(ProjectModel m, Data d) {
        int[] sides = postSides(d, sidesOf(m.stairAnchorSide));
        if (sides.length == 0) return;
        double[] ps = postSize(m);
        double across = ps[0];
        double along = ps[1];
        double t = plateT(m);
        int ka = Math.min(2, d.n);
        int kb = Math.max(ka, d.n - 1);
        double span = d.stepX(kb) - d.stepX(ka);
        d.anchorMax = Math.max(1, (int) Math.floor(span / (along + 5.0)) + 1);
        int cnt = Math.max(1, Math.min(d.anchorMax, m.stairAnchorCount));
        double[] xs = spread(d, cnt);
        List<Double> lens = new ArrayList<>();
        String skip = m.stairAnchorSkip == null ? "" : m.stairAnchorSkip;
        for (int s : sides) {
            for (int i = 0; i < xs.length; i++) {
                if (skip.contains(s + ":" + (i + 1) + ";")) continue;
                double X = xs[i];
                double x0 = X - along / 2.0;
                double x1 = X + along / 2.0;
                double zf = underZ(d, s, x0);
                double zb = underZ(d, s, x1);
                if (Double.isNaN(zf) || Double.isNaN(zb) || Math.min(zf, zb) <= t + 1.0) continue; // casi toca el piso
                Solid p = new Solid();
                p.kind = K_ANCHOR;
                p.side = s;
                p.num = i + 1;
                p.side2 = new double[][]{{x0, t}, {x1, t}, {x1, zb}, {x0, zf}};
                // Al ras de la cara interna de la zanca, hacia afuera (por debajo de ella); o al centro.
                double[] ac = postAcross(d, s, across);
                p.x0 = ac[0];
                p.x1 = ac[1];
                d.solids.add(p);
                addPlate(d, s, (p.x0 + p.x1) / 2.0, across, X, along, t, i + 1);
                lens.add(Math.max(zf, zb) - t);
                d.anchorInfo.add(new double[]{s, X, Math.max(zf, zb) - t});
            }
        }
        if (lens.isEmpty()) return;
        String cut = String.format(Locale.US,
                "Abajo: corte recto 90° (sobre su placa) | Arriba: corte a la inclinación de la zanca (%.1f° tubo / %.1f° tronz.), "
                        + (d.central() ? "se suelda por debajo de la zanca central, al centro"
                        : "se suelda por debajo de la zanca al ras de su cara interna"),
                90.0 - d.angleDeg, d.angleDeg);
        addRowsByLength(d, "Postes anclaje", m.postProfileName, lens, "Poste de anclaje | " + cut, "PA");
        addPlateRows(m, d, lens.size(), across, along, "Placa de los postes de anclaje");
        HelicalRail.Stock st = stock("Postes de anclaje y verticales", m.postProfileName
                + (m.postGauge == null || m.postGauge.isEmpty() ? "" : " (" + m.postGauge + ")"),
                m.frameStockLenM, m.postStockPrice);
        st.pieces.addAll(lens);
        mergeStock(d, st);
    }

    private static void addVerticalPosts(ProjectModel m, Data d) {
        double[] ps = postSize(m);
        double across = ps[0];
        double along = ps[1];
        double t = plateT(m);
        int maxV = Math.max(1, d.n >= 3 ? d.n - 2 : d.n);
        List<Double> lens = new ArrayList<>();
        int act = m.activeStrokeIndex;
        for (int si = 0; si < m.customStrokes.size(); si++) {
            ProjectModel.CustomStroke st = m.customStrokes.get(si);
            if (st.cubeFace != STROKE_VPOST) continue;
            if (si == act) m.maxAllowedCopiesForActiveStroke = maxV;
            int s = d.central() ? 0 : (st.stairSide < 0 ? -1 : 1);
            int cnt = Math.max(1, Math.min(maxV, st.copies));
            int ka = Math.min(2, d.n);
            int kb = Math.max(ka, d.n - 1);
            List<Integer> ks = new ArrayList<>();
            for (int i = 0; i < cnt; i++) {
                int k = cnt == 1 ? ka : (int) Math.round(ka + i * (double) (kb - ka) / (cnt - 1));
                if (!ks.contains(k)) ks.add(k);
            }
            for (int i = 0; i < ks.size(); i++) {
                int member = i + 1;
                if (st.skippedIndices.contains(member)) continue;
                int k = ks.get(i);
                // A la par del peldaño: baja de la parte de abajo de la zanca (no del peldaño) hasta el piso.
                double X = d.stepX(k) + d.stepDepth / 2.0;
                double x0 = X - along / 2.0;
                double x1 = X + along / 2.0;
                double zf = underZ(d, s, x0);
                double zb = underZ(d, s, x1);
                if (Double.isNaN(zf) || Double.isNaN(zb) || Math.min(zf, zb) <= t + 1.0) continue;
                Solid p = new Solid();
                p.kind = K_VPOST;
                p.side = s;
                p.num = k;
                p.stroke = si;
                p.member = member;
                p.side2 = new double[][]{{x0, t}, {x1, t}, {x1, zb}, {x0, zf}};
                double[] ac = postAcross(d, s, across);
                p.x0 = ac[0];
                p.x1 = ac[1];
                d.solids.add(p);
                addPlate(d, s, (p.x0 + p.x1) / 2.0, across, X, along, t, k);
                lens.add(Math.max(zf, zb) - t);
                d.vpostInfo.add(new int[]{s, k});
            }
        }
        if (lens.isEmpty()) return;
        addRowsByLength(d, "Postes vert.", m.postProfileName, lens, String.format(Locale.US,
                "Poste vertical a la par del peldaño, del piso a la parte de abajo de la zanca | Abajo: corte recto 90° (sobre su "
                        + "placa) | Arriba: corte a la inclinación de la zanca (%.1f° tubo / %.1f° tronz.)%s", 90.0 - d.angleDeg,
                d.angleDeg, d.central() ? ", al centro de la zanca" : ", al ras de la cara interna de la zanca"), "PV");
        addPlateRows(m, d, lens.size(), across, along, "Placa de los postes verticales");
        HelicalRail.Stock st = stock("Postes de anclaje y verticales", m.postProfileName
                + (m.postGauge == null || m.postGauge.isEmpty() ? "" : " (" + m.postGauge + ")"),
                m.frameStockLenM, m.postStockPrice);
        st.pieces.addAll(lens);
        mergeStock(d, st);
    }

    /**
     * Postes horizontales a la pared (pincel con linea horizontal): salen de la cara de afuera de la zanca, a la mitad
     * de su alto, a la par del peldaño, con su placa en la punta (contra la pared).
     */
    private static void addHorizontalPosts(ProjectModel m, Data d) {
        double[] ps = postSize(m);
        double a = ps[0];
        double along = ps[1];
        double t = plateT(m);
        double L = Math.max(t + 2.0, m.stairHPostLenCm);
        int maxV = Math.max(1, d.n >= 3 ? d.n - 2 : d.n);
        List<Double> lens = new ArrayList<>();
        int act = m.activeStrokeIndex;
        for (int si = 0; si < m.customStrokes.size(); si++) {
            ProjectModel.CustomStroke st = m.customStrokes.get(si);
            if (st.cubeFace != STROKE_HPOST) continue;
            if (si == act) m.maxAllowedCopiesForActiveStroke = maxV;
            int s = st.stairSide < 0 ? -1 : 1;
            int cnt = Math.max(1, Math.min(maxV, st.copies));
            int ka = Math.min(2, d.n);
            int kb = Math.max(ka, d.n - 1);
            List<Integer> ks = new ArrayList<>();
            for (int i = 0; i < cnt; i++) {
                int k = cnt == 1 ? ka : (int) Math.round(ka + i * (double) (kb - ka) / (cnt - 1));
                if (!ks.contains(k)) ks.add(k);
            }
            double face = d.central() ? s * d.b / 2.0 : s * d.W / 2.0;
            for (int i = 0; i < ks.size(); i++) {
                int member = i + 1;
                if (st.skippedIndices.contains(member)) continue;
                int k = ks.get(i);
                double X = d.stepX(k) + d.stepDepth / 2.0;
                double top = underZ(d, s, X);
                if (Double.isNaN(top)) continue;
                double zc = d.zc0 + X * d.tanA;
                Solid p = new Solid();
                p.kind = K_HPOST;
                p.side = s;
                p.num = k;
                p.stroke = si;
                p.member = member;
                p.side2 = new double[][]{{X - along / 2.0, zc - a / 2.0}, {X + along / 2.0, zc - a / 2.0},
                        {X + along / 2.0, zc + a / 2.0}, {X - along / 2.0, zc + a / 2.0}};
                // El largo se mide de la orilla de la escalera a la pared (en la zanca central el poste pasa por
                // debajo de los peldaños hasta la orilla).
                double end = s * (d.W / 2.0 + L - t);
                p.x0 = Math.min(face, end);
                p.x1 = Math.max(face, end);
                d.solids.add(p);
                Solid pl = new Solid();
                pl.kind = K_PLATE;
                pl.side = s;
                pl.num = k;
                double o = PLATE_OVER_CM;
                pl.side2 = new double[][]{{X - along / 2.0 - o, zc - a / 2.0 - o}, {X + along / 2.0 + o, zc - a / 2.0 - o},
                        {X + along / 2.0 + o, zc + a / 2.0 + o}, {X - along / 2.0 - o, zc + a / 2.0 + o}};
                pl.x0 = Math.min(end, end + s * t);
                pl.x1 = Math.max(end, end + s * t);
                d.solids.add(pl);
                lens.add(Math.abs(end - face));
                d.hpostInfo.add(new int[]{s, k});
            }
        }
        if (lens.isEmpty()) return;
        addRowsByLength(d, "Postes horiz.", m.postProfileName, lens,
                "Poste horizontal a la pared, a la par del peldaño: sale de la cara de " + (d.central() ? "un lado de la zanca central"
                        : "afuera de la zanca") + " a la mitad de su alto | "
                        + "Corte recto 90° en ambos extremos | Placa en la punta (contra la pared)", "PH");
        addPlateRows(m, d, lens.size(), a, along, "Placa de los postes horizontales (contra la pared)");
        HelicalRail.Stock st = stock("Postes de anclaje y verticales", m.postProfileName
                + (m.postGauge == null || m.postGauge.isEmpty() ? "" : " (" + m.postGauge + ")"),
                m.frameStockLenM, m.postStockPrice);
        st.pieces.addAll(lens);
        mergeStock(d, st);
    }

    private static void addPlateRows(ProjectModel m, Data d, int qty, double across, double along, String what) {
        double w = across + 2.0 * PLATE_OVER_CM;
        double l = along + 2.0 * PLATE_OVER_CM;
        String th = m.plateThickCm > 1.0 ? "1/2\"" : "1/4\"";
        ProjectModel.CutPiece p = new ProjectModel.CutPiece("Placa", "Placa acero " + th, qty, Math.max(w, l),
                String.format(Locale.US, "%s: %s x %s, espesor %s | Sobresale 2\" a cada lado del poste | Corte recto",
                        what, len(m, w), len(m, l), th), 0, 0, 0, 0);
        p.label = "PL" + (countRows(d, "Placa") + 1);
        p.number = countRows(d, "Placa") + 1;
        d.rows.add(p);
    }

    private static int countRows(Data d, String group) {
        int c = 0;
        for (ProjectModel.CutPiece p : d.rows) if (group.equals(p.group)) c++;
        return c;
    }

    /** Filas de la lista de cortes agrupadas por largo (redondeado a 1 mm). */
    private static void addRowsByLength(Data d, String group, String profile, List<Double> lens, String desc,
                                        String prefix) {
        List<double[]> g = new ArrayList<>();
        for (double l : lens) {
            double r = Math.round(l * 10.0) / 10.0;
            boolean found = false;
            for (double[] e : g) {
                if (Math.abs(e[0] - r) < 0.05) {
                    e[1]++;
                    found = true;
                    break;
                }
            }
            if (!found) g.add(new double[]{r, 1});
        }
        int base = countRows(d, group);
        for (int i = 0; i < g.size(); i++) {
            ProjectModel.CutPiece p = new ProjectModel.CutPiece(group, profile, (int) g.get(i)[1], g.get(i)[0], desc,
                    0, 0, 0, 0);
            p.label = prefix + (base + i + 1);
            p.number = base + i + 1;
            d.rows.add(p);
        }
    }

    private static HelicalRail.Stock stock(String title, String desc, double stockLenM, double price) {
        HelicalRail.Stock st = new HelicalRail.Stock();
        st.title = title;
        st.profileDesc = desc;
        st.stockLenCm = Math.max(50.0, stockLenM * 100.0);
        st.price = price;
        return st;
    }

    /** Junta las compras del mismo material (mismo titulo y perfil). */
    private static void mergeStock(Data d, HelicalRail.Stock st) {
        for (HelicalRail.Stock o : d.stocks) {
            if (o.title.equals(st.title) && o.profileDesc.equals(st.profileDesc)) {
                o.pieces.addAll(st.pieces);
                return;
            }
        }
        d.stocks.add(st);
    }

    // ------------------------------------------------------------------
    // Barandal: postes sobre la zanca, barandas inclinadas y pasamanos (recto o escalonado)
    // ------------------------------------------------------------------

    /** Medidas de un poste del barandal: {a lo ancho de la escalera, a lo largo (avance)}. */
    private static double[] railPostDims(HelicalRail.Mat t) {
        if (t.round) return new double[]{t.sideA, t.sideA};
        if (t.solera) return new double[]{t.sideA, t.sideB};
        if (t.wide && t.boxy()) return new double[]{Math.min(t.sideA, t.sideB), Math.max(t.sideA, t.sideB)};
        return new double[]{t.sideA, t.sideB};
    }

    /** Seccion del pasamanos / baranda: {a lo ancho de la escalera, alto}. */
    private static double[] sweepDims(HelicalRail.Mat t) {
        if (t.round) return new double[]{t.sideA, t.sideA};
        if (t.solera) return new double[]{t.sideB, t.sideA};
        if (t.wide && t.boxy()) return new double[]{Math.min(t.sideA, t.sideB), Math.max(t.sideA, t.sideB)};
        return new double[]{t.sideA, t.sideB};
    }

    private static void addRail(ProjectModel m, Data d) {
        if (!m.helRailOn) return;
        int[] sides = sidesOf(m.stairRailSide);
        if (sides.length == 0) return;
        for (int s : sides) d.railSides.add(s);
        HelicalRail.Mat pm = HelicalRail.postMat(m);
        HelicalRail.Mat bm = HelicalRail.barMat(m);
        HelicalRail.Mat hm = HelicalRail.handMat(m);
        int style0 = Math.max(0, Math.min(2, m.helHandStyle));
        // Pasamanos escalonado con esquina rolada: los postes son del mismo material que el pasamanos.
        if (style0 == 1) pm = hm;
        double[] pd = railPostDims(pm);
        double[] hd = sweepDims(hm);
        double[] bd = sweepDims(bm);
        int style = Math.max(0, Math.min(2, m.helHandStyle));
        d.railStyle = style;
        double railH = Math.max(30.0, Math.min(150.0, m.helRailHeightCm));
        d.railH = railH;
        // Peldaños encima de la zanca: los postes asientan en la orilla del peldaño (entre peldaños no hay donde).
        int mid = d.onTop() ? 0 : Math.max(0, Math.min(6, m.helMidPosts));
        int rowsN = Math.max(0, Math.min(10, m.helRailBars));
        double cosA = Math.cos(Math.toRadians(d.angleDeg));
        int n = d.n;
        int S = sides.length;
        double hv = hd[1];
        double bend = style == 1 ? Math.max(2.5, 1.5 * Math.max(hd[0], hd[1])) : 0.0;
        // Posiciones de los postes: uno al centro de cada peldaño y los intermedios repartidos entre ellos.
        List<double[]> posts = new ArrayList<>(); // {avance, 1 = de esquina (del peldaño), peldaño}
        for (int k = 1; k <= n; k++) {
            double X = d.stepX(k) + d.stepDepth / 2.0;
            posts.add(new double[]{X, 1, k});
            if (k < n) {
                for (int j = 1; j <= mid; j++) posts.add(new double[]{X + j * d.going / (mid + 1.0), 0, k, j});
            }
        }
        List<Double> postLens = new ArrayList<>();
        List<Double> midLens = new ArrayList<>();
        List<Double> barLens = new ArrayList<>();
        List<Double> handLens = new ArrayList<>();
        double cv = d.stepZ(1) + railH - d.railBase(d.stepX(1) + d.stepDepth / 2.0); // poste de esquina (escalonado)
        double x1c = posts.get(0)[0];
        // Espacio entre la zanca (o la linea de los peldaños) y lo de arriba (pasamanos recto, o la parte de abajo del
        // escalonado), para las barandas.
        double gap = style == 0 ? (hrTop(d, x1c, railH) - hv / cosA) - d.railBase(x1c) : cv - d.rise - hv;
        for (int s : sides) {
            // Sobre la zanca (laterales) o en la orilla del peldaño (peldaños encima de la zanca).
            double xr = d.onTop() ? s * (d.W / 2.0 - pd[0] / 2.0) : s * (d.W / 2.0 - d.b / 2.0);
            List<double[]> withW = new ArrayList<>(); // {avance, ancho a lo largo} para las barandas
            for (double[] q : posts) {
                double X = q[0];
                boolean corner = q[1] > 0.5;
                int k = (int) q[2];
                if (style == 0 || !corner) {
                    double al = pd[1];
                    double x0 = X - al / 2.0;
                    double x1 = X + al / 2.0;
                    double tf, tb;
                    if (style == 0) {
                        tf = hrTop(d, x0, railH) - hv / cosA;
                        tb = hrTop(d, x1, railH) - hv / cosA;
                    } else {
                        tf = d.stepZ(k) + railH - hv;
                        tb = tf;
                    }
                    double bf = d.onTop() ? d.stepZ(k) : d.topZ(x0);
                    double bb = d.onTop() ? d.stepZ(k) : d.topZ(x1);
                    Solid p = new Solid();
                    p.kind = K_RPOST;
                    p.side = s;
                    p.side2 = new double[][]{{x0, bf}, {x1, bb}, {x1, tb}, {x0, tf}};
                    p.x0 = xr - pd[0] / 2.0;
                    p.x1 = xr + pd[0] / 2.0;
                    d.solids.add(p);
                    withW.add(new double[]{X, al});
                    double l = Math.max(tb - bb, tf - bf);
                    if (style == 0 || corner) postLens.add(l);
                    else midLens.add(l);
                } else {
                    // Escalonado: el poste de la esquina es parte del pasamanos (sube, dobla y sigue horizontal).
                    double zt = d.stepZ(k) + railH - hv / 2.0;
                    double xe = k < n ? d.stepX(k + 1) + d.stepDepth / 2.0 - hv / 2.0
                            : X + Math.max(hv, d.stepDepth / 2.0);
                    Sweep w = new Sweep();
                    w.kind = K_HAND;
                    w.side = s;
                    w.w = hd[0];
                    w.v = hv;
                    w.round = hm.round;
                    w.bend = bend;
                    w.pts.add(new double[]{xr, X, d.onTop() ? d.stepZ(k) : d.topZ(X)});
                    w.pts.add(new double[]{xr, X, zt});
                    w.pts.add(new double[]{xr, xe, zt});
                    d.sweeps.add(w);
                    withW.add(new double[]{X, hv});
                }
            }
            if (style == 0) {
                double xs = posts.get(0)[0] - pd[1] / 2.0;
                double xe = posts.get(posts.size() - 1)[0] + pd[1] / 2.0;
                Sweep w = new Sweep();
                w.kind = K_HAND;
                w.side = s;
                w.w = hd[0];
                w.v = hv;
                w.round = hm.round;
                w.pts.add(new double[]{xr, xs, hrTop(d, xs, railH) - (hv / 2.0) / cosA});
                w.pts.add(new double[]{xr, xe, hrTop(d, xe, railH) - (hv / 2.0) / cosA});
                d.sweeps.add(w);
                handLens.add((xe - xs) / cosA);
            }
            // Barandas inclinadas (tramos rectos de poste a poste, puntas a plomo).
            if (rowsN > 0 && gap > (rowsN + 1) * bd[1]) {
                for (int r = 1; r <= rowsN; r++) {
                    double off = r * gap / (rowsN + 1.0);
                    for (int i = 0; i + 1 < withW.size(); i++) {
                        double xa = withW.get(i)[0] + withW.get(i)[1] / 2.0;
                        double xb = withW.get(i + 1)[0] - withW.get(i + 1)[1] / 2.0;
                        if (xb - xa < 1.0) continue;
                        Sweep b = new Sweep();
                        b.kind = K_BAR;
                        b.side = s;
                        b.w = bd[0];
                        b.v = bd[1];
                        b.round = bm.round;
                        b.pts.add(new double[]{xr, xa, d.railBase(xa) + off});
                        b.pts.add(new double[]{xr, xb, d.railBase(xb) + off});
                        d.sweeps.add(b);
                        barLens.add((xb - xa) / cosA);
                    }
                }
            }
        }
        // Lista de cortes.
        String incl = String.format(Locale.US, "%.1f° tubo / %.1f° tronz.", 90.0 - d.angleDeg, d.angleDeg);
        String foot = d.onTop() ? "Abajo: corte recto 90° (sobre la orilla del peldaño)" : "Abajo: corte a la inclinación (" + incl + ")";
        String where = d.onTop() ? "Poste del barandal en la orilla del peldaño" : "Poste del barandal sobre la zanca";
        if (!postLens.isEmpty()) {
            addRowsByLength(d, "Postes barandal", pm.profileName, postLens, style == 0
                    ? (d.onTop() ? where + " | " + foot + " | Arriba: corte a la inclinación de la escalera (" + incl + ")"
                    : where + " | Abajo y arriba: corte a la inclinación de la escalera (" + incl + ")")
                    : where + " | " + foot + " | Arriba: corte recto 90° contra el pasamanos", "PB");
        }
        if (!midLens.isEmpty()) {
            addRowsByLength(d, "Postes barandal", pm.profileName, midLens,
                    "Poste intermedio sobre la zanca | Abajo: corte a la inclinación (" + incl + ") | Arriba: corte recto 90° contra el pasamanos", "PB");
        }
        if (style == 0 && !handLens.isEmpty()) {
            addRowsByLength(d, "Pasamanos", hm.profileName, handLens,
                    String.format(Locale.US, "Pasamanos recto inclinado %.1f° | Corte recto 90° en ambos extremos | Va sobre los postes", d.angleDeg), "PM");
        } else if (style != 0) {
            double hLen = d.going;
            double vLen = cv;
            double lastH = Math.max(hv, d.stepDepth / 2.0) + hv / 2.0;
            if (style == 1) {
                double piece = (vLen - bend) + (hLen - bend) + Math.PI / 2.0 * bend;
                double pieceLast = (vLen - bend) + (lastH - bend) + Math.PI / 2.0 * bend;
                List<Double> l1 = new ArrayList<>();
                for (int i = 0; i < (n - 1) * S; i++) l1.add(piece);
                for (int i = 0; i < S; i++) l1.add(pieceLast);
                addRowsByLength(d, "Pasamanos", hm.profileName, l1, String.format(Locale.US,
                        "Una pieza por peldaño: sube como poste desde %s, se rola a radio %s "
                                + "y sigue horizontal hasta topar con corte recto contra el siguiente | Largo desarrollado",
                        d.onTop() ? "la orilla del peldaño (abajo: corte recto 90°)" : "la zanca (abajo: corte a la inclinación, " + incl + ")",
                        len(null, bend)), "PM");
                handLens.addAll(l1);
            } else {
                List<Double> lv = new ArrayList<>();
                List<Double> lh = new ArrayList<>();
                for (int i = 0; i < n * S; i++) lv.add(vLen);
                for (int i = 0; i < (n - 1) * S; i++) lh.add(hLen);
                for (int i = 0; i < S; i++) lh.add(lastH);
                addRowsByLength(d, "Pasamanos", hm.profileName, lv, "Tramo vertical (poste de la esquina) | "
                        + (d.onTop() ? "Abajo: corte recto 90° (sobre la orilla del peldaño)" : "Abajo: corte a la inclinación (" + incl + ")")
                        + " | Arriba: inglete a 45°", "PM");
                addRowsByLength(d, "Pasamanos", hm.profileName, lh,
                        "Tramo horizontal | Inglete a 45° con su tramo vertical y corte recto 90° contra el siguiente", "PM");
                handLens.addAll(lv);
                handLens.addAll(lh);
            }
        }
        if (!barLens.isEmpty()) {
            addRowsByLength(d, "Barandas", bm.profileName, barLens,
                    String.format(Locale.US, "Baranda inclinada %.1f° de poste a poste | Corte a plomo en ambos extremos (%s)",
                            d.angleDeg, incl), "BI");
        }
        HelicalRail.Stock sp = stock("Postes del barandal", pm.full(), m.frameStockLenM, pm.price);
        sp.pieces.addAll(postLens);
        sp.pieces.addAll(midLens);
        if (!sp.pieces.isEmpty()) mergeStock(d, sp);
        HelicalRail.Stock sb = stock("Barandas inclinadas", bm.full(), m.frameStockLenM, bm.price);
        sb.pieces.addAll(barLens);
        if (!sb.pieces.isEmpty()) mergeStock(d, sb);
        HelicalRail.Stock sh = stock("Pasamanos", hm.full(), m.frameStockLenM, hm.price);
        sh.pieces.addAll(handLens);
        if (!sh.pieces.isEmpty()) mergeStock(d, sh);
        String sideTxt = S == 2 ? "los dos lados" : "lado " + sideName(sides[0]);
        d.railInfo = String.format(Locale.US, "Barandal en %s | Pasamanos a %s sobre la cara del peldaño, %s | %s%s",
                sideTxt, len(m, railH), HAND_STYLES[style].toLowerCase(Locale.US),
                style == 0 ? posts.size() + " postes por lado"
                        : n + " piezas de pasamanos por lado" + (posts.size() > n ? " y " + (posts.size() - n) + " postes intermedios" : ""),
                rowsN > 0 && !barLens.isEmpty() ? String.format(Locale.US, " | %d hilera(s) de barandas", rowsN) : "");
    }

    /** Parte de arriba del pasamanos recto (inclinado) en el avance X. */
    private static double hrTop(Data d, double x, double railH) {
        return d.rise + (x - d.stepDepth / 2.0) * d.tanA + railH;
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

    /** Zancas y triangulos en la lista de cortes (y los postes, placas y barandal). */
    static void addCutRows(ProjectModel m, Data d) {
        if (d == null || d.stringerLen <= 0.0) return;
        m.cutList.addAll(d.rows);
    }

    /** Nombre del acomodo para los PDF. */
    static String layoutName(Data d) {
        switch (d.layout) {
            case 1: return "Zanca central con triángulos";
            case 2: return "Escalones encima de las zancas (triángulos)";
            case 3: return "Zanca central quebrada";
            default: return "Zancas laterales";
        }
    }

    /** Resumen de la escalera (renglon de datos). */
    static String summary(ProjectModel m, Data d) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US,
                "Escalera recta (%s) | %d peldaños, cada uno sube %s y avanza %s | Inclinación %.0f° | Altura %s | "
                        + "Largo en planta %s | Ancho %s (peldaño %s x %s de fondo) | %s: %s de %s",
                layoutName(d).toLowerCase(Locale.US), d.n, len(m, d.rise), len(m, d.going), d.angleDeg, len(m, d.H),
                len(m, d.run), len(m, d.W), len(m, d.stepLen), len(m, d.stepDepth),
                d.central() ? "Zanca central" : "Zancas", stringerName(m), len(m, d.stringerLen)));
        if (d.layout == 3 && d.bentV > 0.0) {
            sb.append(String.format(Locale.US, " (parte inclinada; vertical %s y horizontal %s)", len(m, d.bentV), len(m, d.bentH)));
        }
        if (d.triCount > 0) {
            sb.append(String.format(Locale.US, " | %d triángulos bajo los peldaños (%s de largo, %s al frente)", d.triCount,
                    len(m, d.triLen), len(m, d.triFront)));
        }
        if (!d.anchorInfo.isEmpty()) {
            sb.append(String.format(Locale.US, " | %d poste(s) de anclaje bajo %s", d.anchorInfo.size(),
                    d.central() ? "la zanca central" : "las zancas"));
        }
        if (!d.vpostInfo.isEmpty()) {
            sb.append(String.format(Locale.US, " | %d poste(s) vertical(es) al piso", d.vpostInfo.size()));
        }
        if (!d.hpostInfo.isEmpty()) {
            sb.append(String.format(Locale.US, " | %d poste(s) horizontal(es) a la pared (a %s de la orilla de la escalera)",
                    d.hpostInfo.size(), len(m, m.stairHPostLenCm)));
        }
        if (!d.railInfo.isEmpty()) sb.append(" | ").append(d.railInfo);
        if (d.needH > 0.0) {
            sb.append(String.format(Locale.US,
                    " | AVISO: la zanca de %s de peralte no cubre todo el peldaño; se ocupa una de %s o más "
                            + "(o un peldaño de menos fondo, o menos inclinación)",
                    len(m, d.h), len(m, d.needH)));
        }
        return sb.toString();
    }

    static String len(ProjectModel m, double cm) {
        return LocalizationHelper.formatShortLength(cm, m == null ? ProjectModel.UnitSystem.METRIC : m.unitSystem);
    }
}
