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

    /** Grupo del pincel (CustomStroke.cubeFace) de los postes verticales de la escalera recta. */
    static final int STROKE_VPOST = 10;
    /** Tipos de pasamanos de la escalera recta (sin espiral). */
    static final String[] HAND_STYLES = {
            "Pasamanos recto inclinado (sigue la escalera)",
            "Pasamanos escalonado con esquina rolada (poste y pasamanos de una pieza)",
            "Pasamanos escalonado con esquinas cuadradas (cortes a 45°)"};
    /** Placa al pie de los postes que llegan al piso: sobresale esto a cada lado del poste (cm). */
    static final double PLATE_OVER_CM = 5.08;

    static final int K_ANCHOR = 1, K_VPOST = 2, K_RPOST = 3, K_PLATE = 4, K_HAND = 5, K_BAR = 6;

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
        return s < 0 ? "izquierdo" : "derecho";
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
        addAnchors(m, d);
        addVerticalPosts(m, d);
        addRail(m, d);
        return d;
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
        int[] sides = sidesOf(m.stairAnchorSide);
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
                double zf = d.botZ(x0);
                double zb = d.botZ(x1);
                if (zf <= t + 1.0) continue; // la zanca ya casi toca el piso
                Solid p = new Solid();
                p.kind = K_ANCHOR;
                p.side = s;
                p.num = i + 1;
                p.side2 = new double[][]{{x0, t}, {x1, t}, {x1, zb}, {x0, zf}};
                // Al ras de la cara interna de la zanca, hacia afuera (por debajo de ella).
                double xi = s * (d.W / 2.0 - d.b);
                p.x0 = Math.min(xi, xi + s * across);
                p.x1 = Math.max(xi, xi + s * across);
                d.solids.add(p);
                addPlate(d, s, (p.x0 + p.x1) / 2.0, across, X, along, t, i + 1);
                lens.add(zb - t);
                d.anchorInfo.add(new double[]{s, X, zb - t});
            }
        }
        if (lens.isEmpty()) return;
        String cut = String.format(Locale.US,
                "Abajo: corte recto 90° (sobre su placa) | Arriba: corte a la inclinación de la zanca (%.1f° tubo / %.1f° tronz.), "
                        + "se suelda por debajo de la zanca al ras de su cara interna",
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
            int s = st.stairSide < 0 ? -1 : 1;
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
                // Pegado a la orilla de atras del peldaño (asi no choca con el de abajo), por dentro de la zanca.
                double x1 = d.stepX(k) + d.stepDepth;
                double x0 = x1 - along;
                double zt = d.stepZ(k) - d.stepEdge;
                if (zt <= t + 1.0) continue;
                Solid p = new Solid();
                p.kind = K_VPOST;
                p.side = s;
                p.num = k;
                p.stroke = si;
                p.member = member;
                p.side2 = new double[][]{{x0, t}, {x1, t}, {x1, zt}, {x0, zt}};
                double xi = s * (d.W / 2.0 - d.b);
                p.x0 = Math.min(xi, xi - s * across);
                p.x1 = Math.max(xi, xi - s * across);
                d.solids.add(p);
                addPlate(d, s, (p.x0 + p.x1) / 2.0, across, (x0 + x1) / 2.0, along, t, k);
                lens.add(zt - t);
                d.vpostInfo.add(new int[]{s, k});
            }
        }
        if (lens.isEmpty()) return;
        addRowsByLength(d, "Postes vert.", m.postProfileName, lens,
                "Poste vertical del piso a la parte de abajo del peldaño | Corte recto 90° en ambos extremos | "
                        + "Pegado a la orilla de atrás del peldaño, por dentro de la zanca", "PV");
        addPlateRows(m, d, lens.size(), across, along, "Placa de los postes verticales");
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
        int mid = Math.max(0, Math.min(6, m.helMidPosts));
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
        double cv = d.stepZ(1) + railH - d.topZ(d.stepX(1) + d.stepDepth / 2.0); // poste de esquina (escalonado)
        double x1c = posts.get(0)[0];
        // Espacio entre la zanca y lo de arriba (pasamanos recto, o la parte de abajo del escalonado), para las barandas.
        double gap = style == 0 ? (hrTop(d, x1c, railH) - hv / cosA) - d.topZ(x1c) : cv - d.rise - hv;
        for (int s : sides) {
            double xr = s * (d.W / 2.0 - d.b / 2.0);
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
                    Solid p = new Solid();
                    p.kind = K_RPOST;
                    p.side = s;
                    p.side2 = new double[][]{{x0, d.topZ(x0)}, {x1, d.topZ(x1)}, {x1, tb}, {x0, tf}};
                    p.x0 = xr - pd[0] / 2.0;
                    p.x1 = xr + pd[0] / 2.0;
                    d.solids.add(p);
                    withW.add(new double[]{X, al});
                    double l = Math.max(tb - d.topZ(x1), tf - d.topZ(x0));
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
                    w.pts.add(new double[]{xr, X, d.topZ(X)});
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
                        b.pts.add(new double[]{xr, xa, d.topZ(xa) + off});
                        b.pts.add(new double[]{xr, xb, d.topZ(xb) + off});
                        d.sweeps.add(b);
                        barLens.add((xb - xa) / cosA);
                    }
                }
            }
        }
        // Lista de cortes.
        String incl = String.format(Locale.US, "%.1f° tubo / %.1f° tronz.", 90.0 - d.angleDeg, d.angleDeg);
        if (!postLens.isEmpty()) {
            addRowsByLength(d, "Postes barandal", pm.profileName, postLens, style == 0
                    ? "Poste del barandal sobre la zanca | Abajo y arriba: corte a la inclinación de la escalera (" + incl + ")"
                    : "Poste del barandal sobre la zanca | Abajo: corte a la inclinación (" + incl + ") | Arriba: corte recto 90° contra el pasamanos", "PB");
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
                        "Una pieza por peldaño: sube como poste desde la zanca (abajo: corte a la inclinación, %s), se rola a radio %s "
                                + "y sigue horizontal hasta topar con corte recto contra el siguiente | Largo desarrollado",
                        incl, len(null, bend)), "PM");
                handLens.addAll(l1);
            } else {
                List<Double> lv = new ArrayList<>();
                List<Double> lh = new ArrayList<>();
                for (int i = 0; i < n * S; i++) lv.add(vLen);
                for (int i = 0; i < (n - 1) * S; i++) lh.add(hLen);
                for (int i = 0; i < S; i++) lh.add(lastH);
                addRowsByLength(d, "Pasamanos", hm.profileName, lv, "Tramo vertical (poste de la esquina) | Abajo: corte a la inclinación ("
                        + incl + ") | Arriba: inglete a 45°", "PM");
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

    /** Las dos zancas en la lista de cortes (y los postes, placas y barandal). */
    static void addCutRows(ProjectModel m, Data d) {
        if (d == null || d.stringerLen <= 0.0) return;
        addStringerRow(m, d);
        m.cutList.addAll(d.rows);
    }

    private static void addStringerRow(ProjectModel m, Data d) {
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
        if (!d.anchorInfo.isEmpty()) {
            sb.append(String.format(Locale.US, " | %d poste(s) de anclaje bajo las zancas", d.anchorInfo.size()));
        }
        if (!d.vpostInfo.isEmpty()) {
            sb.append(String.format(Locale.US, " | %d poste(s) vertical(es) al piso", d.vpostInfo.size()));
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
