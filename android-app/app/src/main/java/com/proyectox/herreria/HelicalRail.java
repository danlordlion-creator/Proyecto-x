package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Escalera helicoidal: postes de union entre escalones y pasamanos (postes, barandas inclinadas y pasamanos
 * rolado en espiral). Java puro (sin Android): calcula la geometria que usan la vista 3D, los PDF y la lista de cortes.
 *
 * Coordenadas del peldaño: x a lo ancho, y hacia afuera (el centro del giro es el origen). La esquina TRASERA del
 * frente es (+R sen, R cos): es la que queda junto al escalon de abajo. Ahi van el poste de union (bajando al
 * escalon de abajo) y el poste del pasamanos (subiendo).
 */
final class HelicalRail {

    private HelicalRail() {
    }

    /** Material de una pieza con sus medidas en cm. */
    static final class Mat {
        String profileName = "";
        String gauge = "";
        String desc = "";
        double sideA = 2.54;
        double sideB = 2.54;
        double wallCm = 0.3;
        boolean round = false;
        boolean solera = false;
        boolean angle = false;
        double price = 0.0;
        double stockLenCm = 600.0;

        String full() {
            return profileName + (gauge == null || gauge.isEmpty() ? "" : " (" + gauge + ")");
        }
    }

    /** Grupo de compra (se optimiza por tramos en GeometryEngine). */
    static final class Stock {
        String title;
        String profileDesc;
        final List<Double> pieces = new ArrayList<>();
        double stockLenCm;
        double price;
    }

    /** Pieza rolada en espiral (pasamanos o baranda inclinada). */
    static final class Helix {
        /** Radio en planta del eje de la pieza (cm). */
        double radius;
        /** Altura del eje sobre la cara de arriba del escalon, medida en el centro del poste (cm). */
        double offset;
        /** Ancho (hacia afuera) y alto (vertical) de la seccion (cm). */
        double width;
        double height;
        boolean round;
        /** Largo desarrollado (cm) e inclinacion (grados) en su radio. */
        double length;
        double slopeDeg;
        double rollRadius;
    }

    static final class Data {
        /** Giro entre peldaños y traslape (radianes). */
        double turnRad;
        double overlapRad;
        int steps;

        // ---- Poste de union (en la esquina trasera de cada escalon, del 2 en adelante) ----
        boolean linkOn;
        Mat link;
        /** Seccion del poste en coordenadas del peldaño (de arriba) que lo lleva. */
        double[][] linkPoly;
        /** Arriba y abajo del poste respecto a la cara de arriba de su escalon (negativos = hacia abajo). */
        double linkTopOff;
        double linkBotOff;
        double linkLen;

        // ---- Pasamanos ----
        boolean railOn;
        Mat post;
        Mat bar;
        Mat hand;
        double heightCm;
        double[][] postPoly;
        /** Tramos de cada poste {de, a} respecto a la cara de arriba de su escalon. */
        final List<double[]> postSegs = new ArrayList<>();
        /** true = opcion de solera: postes enteros por dentro y soleras enteras por fuera. */
        boolean wholePosts;
        /** Centro del poste: radio en planta y angulo del peldaño (desde el eje del peldaño hacia la esquina). */
        double postR;
        double postBeta;
        /** Extension angular (rad) del pasamanos y las barandas mas alla del centro de los postes de los extremos. */
        double extRad;
        Helix handrail;
        final List<Helix> bars = new ArrayList<>();
        /** Subida por radian de giro (cm / rad). */
        double risePerRad;
        double pitchPerTurnCm;
        String info = "";

        final List<Stock> stocks = new ArrayList<>();
    }

    private static double gaugeMm(String gauge, double def) {
        if (gauge != null) {
            java.util.regex.Matcher mt = java.util.regex.Pattern.compile("\\(([0-9]+(?:\\.[0-9]+)?) mm\\)").matcher(gauge);
            if (mt.find()) {
                try {
                    return Double.parseDouble(mt.group(1));
                } catch (Exception ignored) {
                    // se usa el valor por defecto
                }
            }
        }
        return def;
    }

    private static Mat mat(String name, String gauge, String desc, double aIn, double bIn, boolean round,
                           boolean solera, boolean angle, double price, double stockLenM) {
        Mat t = new Mat();
        t.profileName = name == null ? "" : name;
        t.gauge = gauge == null ? "" : gauge;
        t.desc = desc == null ? "" : desc;
        t.sideA = Math.max(0.1, aIn * 2.54);
        t.sideB = Math.max(0.1, bIn * 2.54);
        t.round = round;
        t.solera = solera;
        t.angle = angle;
        t.wallCm = solera ? Math.min(t.sideA, t.sideB) : Math.max(0.05, gaugeMm(gauge, 3.0) / 10.0);
        t.price = price;
        t.stockLenCm = Math.max(50.0, stockLenM * 100.0);
        return t;
    }

    static Mat linkMat(ProjectModel m) {
        return mat(m.helLinkProfileName, m.helLinkGauge, m.helLinkDesc, m.helLinkSideAIn, m.helLinkSideBIn,
                m.helLinkRound, m.helLinkSolera, m.helLinkAngle, m.helLinkPrice, m.frameStockLenM);
    }

    static Mat postMat(ProjectModel m) {
        return mat(m.helPostProfileName, m.helPostGauge, m.helPostDesc, m.helPostSideAIn, m.helPostSideBIn,
                m.helPostRound, m.helPostSolera, m.helPostAngle, m.helPostPrice, m.frameStockLenM);
    }

    static Mat barMat(ProjectModel m) {
        return mat(m.helBarProfileName, m.helBarGauge, m.helBarDesc, m.helBarSideAIn, m.helBarSideBIn,
                m.helBarRound, m.helBarSolera, m.helBarAngle, m.helBarPrice, m.frameStockLenM);
    }

    static Mat handMat(ProjectModel m) {
        return mat(m.helHandProfileName, m.helHandGauge, m.helHandDesc, m.helHandSideAIn, m.helHandSideBIn,
                m.helHandRound, m.helHandSolera, m.helHandAngle, m.helHandPrice, m.frameStockLenM);
    }

    /** Medidas de un poste vertical: {hacia afuera (radial), a lo ancho (tangencial)}. */
    private static double[] postDims(Mat t) {
        if (t.round) return new double[]{t.sideA, t.sideA};
        if (t.solera) return new double[]{t.sideB, t.sideA}; // ancho hacia afuera, grosor a lo ancho
        return new double[]{t.sideA, t.sideB};
    }

    private static String len(ProjectModel m, double cm) {
        return LocalizationHelper.formatShortLength(cm, m.unitSystem);
    }

    // ------------------------------------------------------------------
    // Esquina trasera del frente del peldaño
    // ------------------------------------------------------------------

    /** Datos del peldaño que se necesitan para acomodar postes en su esquina trasera. */
    private static final class Corner {
        double R;
        double s;
        double c;
        boolean curved;
        /** tau del lado del peldaño = kS * (R - r) (tau = hacia adentro del peldaño, desde el radio de la esquina). */
        double kS;

        double[] pt(double r, double tau) {
            return new double[]{r * s - tau * c, r * c + tau * s};
        }

        double tauSide(double r) {
            return kS * (R - r);
        }

        /** Lado del escalon de abajo (antes del traslape): espejo del lado de este escalon. */
        double tauLower(double r) {
            return -kS * (R - r);
        }

        /** Radio de la cara de afuera del poste para que quede dentro del frente (con "ins" de margen). */
        double outerR(double ins, double tauMax) {
            if (curved) {
                double rr = R - ins;
                return Math.sqrt(Math.max(1.0, rr * rr - tauMax * tauMax));
            }
            return (R * c - ins - tauMax * s) / Math.max(1e-6, c);
        }
    }

    /**
     * Acomoda un poste (rad x tan) en la esquina: regresa {radio de la cara de afuera, tau de la cara del lado}.
     * ins = margen contra el frente y el lado (grosor del angulo cuando va por dentro de la pestaña).
     * lowerOv &gt;= 0: ademas queda por fuera del escalon de abajo ya traslapado lowerOv radianes.
     */
    private static double[] place(Corner k, double rad, double tan, double ins, double lowerOv, boolean avoidLower) {
        double ro = k.R - ins;
        double t0 = ins;
        for (int it = 0; it < 6; it++) {
            double ri = Math.max(1.0, ro - rad);
            t0 = ins + Math.max(0.0, Math.max(k.tauSide(ro), k.tauSide(ri)));
            if (avoidLower) {
                t0 = Math.max(t0, Math.max(k.tauLower(ro) + ro * Math.sin(lowerOv), k.tauLower(ri) + ri * Math.sin(lowerOv)));
            }
            ro = k.outerR(ins, t0 + tan);
        }
        return new double[]{ro, t0};
    }

    private static double[][] rectPoly(Corner k, double ro, double t0, double rad, double tan) {
        return new double[][]{k.pt(ro, t0), k.pt(ro, t0 + tan), k.pt(ro - rad, t0 + tan), k.pt(ro - rad, t0)};
    }

    /**
     * Seccion del poste: rectangulo, tubo redondo (poligono) o angulo en L con el lomo hacia afuera (las caras planas
     * miran al frente y al escalon de abajo). La L empieza en su esquina de adentro para dibujarse en abanico.
     */
    private static double[][] postSection(Corner k, Mat t, double ro, double t0, double rad, double tan) {
        if (t.round) {
            double rr = rad / 2.0;
            double cr = ro - rr;
            double ct = t0 + rr;
            int nf = 14;
            double[][] p = new double[nf][];
            for (int i = 0; i < nf; i++) {
                double a = 2.0 * Math.PI * i / nf;
                p[i] = k.pt(cr + rr * Math.cos(a), ct + rr * Math.sin(a));
            }
            return p;
        }
        if (t.angle) {
            double th = Math.max(0.1, Math.min(Math.min(rad, tan) / 2.0, t.wallCm));
            return new double[][]{
                    k.pt(ro - th, t0 + th), k.pt(ro - rad, t0 + th), k.pt(ro - rad, t0),
                    k.pt(ro, t0), k.pt(ro, t0 + tan), k.pt(ro - th, t0 + tan)};
        }
        return rectPoly(k, ro, t0, rad, tan);
    }

    // ------------------------------------------------------------------
    // Calculo
    // ------------------------------------------------------------------

    /** Calcula todo; se llama al final del peldaño (ya hay medidas del angulo y cantidad de peldaños). */
    static Data compute(ProjectModel m) {
        Data d = new Data();
        int n = Math.max(1, m.helSteps);
        d.steps = n;
        double R = m.helDiamCm / 2.0;
        double half = Math.toRadians(m.helStepAngleDeg / 2.0);
        double tl = Math.max(0.15, m.helThickCm);
        double legE = Math.max(m.helLegCm, tl);
        double rise = m.helRiseCm;
        boolean inv = m.helAngleInverted;

        Corner k = new Corner();
        k.R = R;
        k.s = Math.sin(half);
        k.c = Math.cos(half);
        k.curved = m.helFrontCurved;
        double rho = GeometryEngine.HEL_POLE_OD_CM / 2.0;
        double hb = m.helEndHalfCm > 0.0 ? m.helEndHalfCm : rho * k.s;
        double yb = m.helEndHalfCm > 0.0 ? rho : rho * k.c;
        double dx = hb - R * k.s;
        double dy = yb - R * k.c;
        double dl = Math.max(1e-6, Math.hypot(dx, dy));
        dx /= dl;
        dy /= dl;
        double dR = dx * k.s + dy * k.c;
        double dT = -dx * k.c + dy * k.s;
        k.kS = dT / Math.max(1e-6, -dR);

        // ---- Postes de union ----
        double overlap = 0.0;
        d.linkOn = m.helLinkOn && n >= 2;
        if (d.linkOn) {
            Mat t = linkMat(m);
            d.link = t;
            double[] dm = postDims(t);
            double rad = Math.min(dm[0], R * 0.4);
            double tan = Math.min(dm[1], R * 0.4);
            if (inv) {
                // Angulo invertido: el poste baja al filo, por debajo de la cara plana; el escalon de abajo no se traslapa.
                double[] pl = place(k, rad, tan, 0.0, 0.0, true);
                d.linkPoly = postSection(k, t, pl[0], pl[1], rad, tan);
                d.linkTopOff = -legE;
                d.linkBotOff = -rise - legE;
            } else {
                // Angulo de siempre: el poste va por dentro de la pestaña que apunta al piso; el escalon se traslapa lo
                // necesario para que el escalon de abajo toque el poste por fuera de su angulo (poste a plomo).
                double[] pl = place(k, rad, tan, tl, 0.0, false);
                double ro = pl[0];
                double t0 = pl[1];
                double ri = Math.max(1.0, ro - rad);
                overlap = Math.min((t0 - k.tauLower(ro)) / ro, (t0 - k.tauLower(ri)) / ri);
                overlap = Math.max(0.0, Math.min(overlap, half));
                d.linkPoly = postSection(k, t, ro, t0, rad, tan);
                d.linkTopOff = -tl;
                d.linkBotOff = -rise - legE;
            }
            d.linkLen = d.linkTopOff - d.linkBotOff;
        }
        d.overlapRad = overlap;
        d.turnRad = Math.max(1e-4, 2.0 * half - overlap);
        d.risePerRad = rise / d.turnRad;
        d.pitchPerTurnCm = d.risePerRad * 2.0 * Math.PI;

        // ---- Pasamanos ----
        d.railOn = m.helRailOn && n >= 2;
        if (d.railOn) {
            d.post = postMat(m);
            d.bar = barMat(m);
            d.hand = handMat(m);
            double H = Math.max(30.0, Math.min(150.0, m.helRailHeightCm));
            d.heightCm = H;
            double[] pd = postDims(d.post);
            double prad = Math.min(pd[0], R * 0.4);
            double ptan = Math.min(pd[1], R * 0.4);
            // Angulo de siempre: el poste se para sobre la pestaña, al filo de la esquina.
            // Angulo invertido: por dentro de las pestañas que suben, parado sobre la cara plana.
            double ins = inv ? tl : 0.0;
            double base = inv ? -(legE - tl) : 0.0;
            double[] pl = place(k, prad, ptan, ins, 0.0, false);
            d.postPoly = postSection(k, d.post, pl[0], pl[1], prad, ptan);
            double[] pc = k.pt(pl[0] - prad / 2.0, pl[1] + ptan / 2.0);
            d.postR = Math.hypot(pc[0], pc[1]);
            d.postBeta = Math.atan2(pc[0], pc[1]);
            d.extRad = (ptan / 2.0) / Math.max(1.0, d.postR);

            // Pasamanos: descansa sobre los postes.
            Mat h = d.hand;
            double hw;
            double hv;
            if (h.round) {
                hw = h.sideA;
                hv = h.sideA;
            } else if (h.solera) {
                hw = h.sideB;
                hv = h.sideA;
            } else {
                hw = Math.max(h.sideA, h.sideB);
                hv = Math.min(h.sideA, h.sideB);
            }
            double top = H - hv;
            double sweep = (n - 1) * d.turnRad + 2.0 * d.extRad;
            d.handrail = helix(d, d.postR, H - hv / 2.0, hw, hv, h.round, sweep);

            // Barandas inclinadas.
            Mat b = d.bar;
            d.wholePosts = b.solera;
            double bw;
            double bv;
            if (b.round) {
                bw = b.sideA;
                bv = b.sideA;
            } else if (b.solera) {
                bw = b.sideA;
                bv = b.sideB; // solera de canto: el ancho va vertical
            } else {
                bw = Math.min(b.sideA, b.sideB);
                bv = Math.max(b.sideA, b.sideB);
            }
            double barR = d.wholePosts ? d.postR + prad / 2.0 + bw / 2.0 : d.postR;
            int kb = Math.max(0, Math.min(10, m.helRailBars));
            // Que quepan: cada tramo de poste entre barandas debe medir al menos 2 cm.
            while (kb > 0 && !d.wholePosts && (top - base - kb * bv) / (kb + 1) < 2.0) kb--;
            while (kb > 0 && d.wholePosts && (top - kb * bv) / (kb + 1) < 1.0) kb--;
            double[] offs = new double[kb];
            for (int j = 0; j < kb; j++) offs[j] = (j + 1) * top / (kb + 1);
            for (int j = 0; j < kb; j++) {
                d.bars.add(helix(d, barR, offs[j], bw, bv, b.round, sweep));
            }
            if (d.wholePosts || kb == 0) {
                d.postSegs.add(new double[]{base, top});
            } else {
                double z = base;
                for (int j = 0; j < kb; j++) {
                    d.postSegs.add(new double[]{z, offs[j] - bv / 2.0});
                    z = offs[j] + bv / 2.0;
                }
                d.postSegs.add(new double[]{z, top});
            }
        }
        buildStocksAndInfo(m, d);
        return d;
    }

    private static Helix helix(Data d, double r, double off, double w, double v, boolean round, double sweep) {
        Helix x = new Helix();
        x.radius = r;
        x.offset = off;
        x.width = w;
        x.height = v;
        x.round = round;
        double tanA = d.risePerRad / Math.max(1.0, r);
        x.slopeDeg = Math.toDegrees(Math.atan(tanA));
        x.length = sweep * Math.sqrt(r * r + d.risePerRad * d.risePerRad);
        x.rollRadius = r * (1.0 + tanA * tanA);
        return x;
    }

    // ------------------------------------------------------------------
    // Lista de cortes, compras y textos
    // ------------------------------------------------------------------

    private static void buildStocksAndInfo(ProjectModel m, Data d) {
        StringBuilder info = new StringBuilder();
        int n = d.steps;
        if (d.linkOn) {
            Stock st = new Stock();
            st.title = "Postes de unión (escalones)";
            st.profileDesc = d.link.full();
            for (int i = 0; i < n - 1; i++) st.pieces.add(d.linkLen);
            st.stockLenCm = d.link.stockLenCm;
            st.price = d.link.price;
            d.stocks.add(st);
            info.append(String.format(Locale.US, "Postes de unión: %d de %s", n - 1, len(m, d.linkLen)));
            if (d.overlapRad > 1e-6) {
                info.append(String.format(Locale.US, " (cada escalón se traslapa %.1f° con el de abajo)",
                        Math.toDegrees(d.overlapRad)));
            }
        }
        if (d.railOn) {
            double postTotal = 0.0;
            for (double[] sg : d.postSegs) postTotal += sg[1] - sg[0];
            Stock sp = new Stock();
            sp.title = "Postes del pasamanos";
            sp.profileDesc = d.post.full();
            for (int i = 0; i < n; i++) {
                for (double[] sg : d.postSegs) sp.pieces.add(sg[1] - sg[0]);
            }
            sp.stockLenCm = d.post.stockLenCm;
            sp.price = d.post.price;
            d.stocks.add(sp);
            if (!d.bars.isEmpty()) {
                Stock sb = new Stock();
                sb.title = d.wholePosts ? "Soleras inclinadas (roladas)" : "Barandas inclinadas (roladas)";
                sb.profileDesc = d.bar.full();
                for (Helix b : d.bars) sb.pieces.add(b.length);
                sb.stockLenCm = d.bar.stockLenCm;
                sb.price = d.bar.price;
                d.stocks.add(sb);
            }
            Stock sh = new Stock();
            sh.title = "Pasamanos (rolado en espiral)";
            sh.profileDesc = d.hand.full();
            sh.pieces.add(d.handrail.length);
            sh.stockLenCm = d.hand.stockLenCm;
            sh.price = d.hand.price;
            d.stocks.add(sh);

            if (info.length() > 0) info.append("\n");
            info.append(String.format(Locale.US, "Pasamanos a %s sobre cada escalón | %d postes de %s%s | %d %s",
                    len(m, d.heightCm), n, len(m, postTotal),
                    (d.postSegs.size() > 1) ? String.format(Locale.US, " (en %d tramos)", d.postSegs.size()) : " (enteros)",
                    d.bars.size(), d.wholePosts ? "soleras inclinadas por fuera de los postes" : "barandas inclinadas"));
            info.append("\n").append(rollText(m, d, d.handrail, "Pasamanos"));
            if (!d.bars.isEmpty()) info.append("\n").append(rollText(m, d, d.bars.get(0), d.wholePosts ? "Soleras" : "Barandas"));
        }
        d.info = info.toString();
    }

    static String rollText(ProjectModel m, Data d, Helix h, String what) {
        return String.format(Locale.US,
                "%s: largo desarrollado %s | rolar a radio %s (radio en planta %s) | inclinación %.1f° | sube %s por vuelta",
                what, len(m, h.length), len(m, h.rollRadius), len(m, h.radius), h.slopeDeg, len(m, d.pitchPerTurnCm));
    }

    /** Agrega a la lista de cortes las piezas de union y del pasamanos (ya multiplicadas por los peldaños). */
    static void addCutRows(ProjectModel m, Data d) {
        if (d == null) return;
        int n = d.steps;
        if (d.linkOn) {
            String desc = m.helAngleInverted
                    ? "Corte recto 90° en ambos extremos | Va al filo de la esquina trasera, por debajo de la cara plana del escalón de arriba | Baja y se suelda por fuera de la pestaña del escalón de abajo"
                    : "Corte recto 90° en ambos extremos | Va por dentro de la pestaña que apunta al piso, en la esquina trasera del escalón de arriba" + (d.link.angle ? ", con las caras planas hacia afuera" : "")
                    + " | Baja a plomo y se suelda por fuera del ángulo del escalón de abajo (escalones traslapados " + String.format(Locale.US, "%.1f°", Math.toDegrees(d.overlapRad)) + ")";
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Unión", d.link.profileName, n - 1, d.linkLen, desc, 0, 0, 0, 0);
            p.label = "U1";
            p.number = 1;
            m.cutList.add(p);
        }
        if (d.railOn) {
            double cutTop = d.handrail.slopeDeg;
            int num = 1;
            for (int s = 0; s < d.postSegs.size(); s++) {
                double[] sg = d.postSegs.get(s);
                boolean first = s == 0;
                boolean last = s == d.postSegs.size() - 1;
                String bot = first
                        ? (m.helAngleInverted ? "Abajo: 90° tubo (0° tronz.), parado sobre la cara plana, por dentro de las pestañas"
                        : "Abajo: 90° tubo (0° tronz.), parado sobre la pestaña en la esquina trasera del escalón")
                        : String.format(Locale.US, "Abajo: %.1f° tubo (%.1f° tronz.), contra la baranda inclinada", 90.0 - cutTop, cutTop);
                String topS = last
                        ? String.format(Locale.US, "Arriba: %.1f° tubo (%.1f° tronz.), por debajo del pasamanos", 90.0 - cutTop, cutTop)
                        : String.format(Locale.US, "Arriba: %.1f° tubo (%.1f° tronz.), contra la baranda inclinada", 90.0 - cutTop, cutTop);
                String what = d.postSegs.size() > 1
                        ? String.format(Locale.US, "Tramo %d de %d del poste del pasamanos (de abajo hacia arriba)", s + 1, d.postSegs.size())
                        : (d.wholePosts && !d.bars.isEmpty() ? "Poste entero del pasamanos; las soleras pasan por fuera" : "Poste entero del pasamanos");
                ProjectModel.CutPiece p = new ProjectModel.CutPiece("Postes pas.", d.post.profileName, n, sg[1] - sg[0],
                        bot + " | " + topS + " | " + what, 0, 0, 0, 0);
                p.label = "PP" + num;
                p.number = num;
                num++;
                m.cutList.add(p);
            }
            if (!d.bars.isEmpty()) {
                Helix b = d.bars.get(0);
                String desc = String.format(Locale.US,
                        "Extremos a plomo: %.1f° tubo (%.1f° tronz.) | Rolar a radio %s (en planta %s, inclinación %.1f°, sube %s por vuelta) | %s",
                        90.0 - b.slopeDeg, b.slopeDeg, len(m, b.rollRadius), len(m, b.radius), b.slopeDeg, len(m, d.pitchPerTurnCm),
                        d.wholePosts ? "Solera de canto, entera, por fuera de los postes" : "Entera; los postes se cortan en tramos entre barandas");
                ProjectModel.CutPiece p = new ProjectModel.CutPiece("Barandas", d.bar.profileName, d.bars.size(), b.length, desc, 0, 0, 0, 0);
                p.label = "B1";
                p.number = 1;
                m.cutList.add(p);
            }
            Helix h = d.handrail;
            String desc = String.format(Locale.US,
                    "Extremos a escuadra 90° | Rolar a radio %s (en planta %s, inclinación %.1f°, sube %s por vuelta) | Descansa sobre los postes; agregar lo que pida la roladora para sujetar",
                    len(m, h.rollRadius), len(m, h.radius), h.slopeDeg, len(m, d.pitchPerTurnCm));
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Pasamanos", d.hand.profileName, 1, h.length, desc, 0, 0, 0, 0);
            p.label = "PM1";
            p.number = 1;
            m.cutList.add(p);
        }
    }

    /** Altura (desde el piso) de lo mas alto de la escalera: poste central o pasamanos. */
    static double topHeight(ProjectModel m) {
        double pole = m.plateThickCm + m.helPoleLenCm;
        Data d = m.helRailData;
        if (d != null && d.railOn) {
            pole = Math.max(pole, d.steps * m.helRiseCm + d.heightCm);
        }
        return pole;
    }
}
