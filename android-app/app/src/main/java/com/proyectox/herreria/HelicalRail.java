package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Escalera helicoidal: postes de union entre escalones y pasamanos (postes, barandas inclinadas y pasamanos).
 * Java puro (sin Android): calcula la geometria que usan la vista 3D, los PDF y la lista de cortes.
 *
 * Coordenadas del peldaño: x a lo ancho, y hacia afuera (el centro del giro es el origen). La esquina TRASERA del
 * frente es (+R sen, R cos): es la que queda junto al escalon de abajo. Ahi van el poste de union (bajando al
 * escalon de abajo) y el poste del pasamanos (subiendo).
 *
 * Tipos de pasamanos (helHandStyle):
 *  0 = rolado en espiral (sube parejo con la escalera).
 *  1 = escalonado con esquina rolada: en cada escalon UNA pieza del mismo material que sube como poste desde la
 *      esquina delantera, se rola (dobla) solo en la esquina de arriba y sigue en horizontal hasta topar con corte recto
 *      contra el costado del poste siguiente. Los postes intermedios son rectos, con corte recto.
 *  2 = escalonado con esquinas cuadradas: los mismos tramos, cortados a 45° (inglete) en cada esquina.
 *
 * Barandas inclinadas contra postes (estilos 0 y 2, sin solera):
 *  - baranda igual o mas ancha (hacia afuera) que el poste: la baranda va entera y rolada; los postes se cortan en
 *    tramos entre baranda y baranda (con las puntas a la inclinacion de la baranda).
 *  - baranda mas angosta que el poste: los postes van enteros y la baranda va en tramos cortos rectos (sin rolar)
 *    de poste a poste, con las puntas cortadas a plomo y al angulo en planta para empatar contra las caras de los postes.
 */
final class HelicalRail {

    private HelicalRail() {
    }

    static final String[] HAND_STYLES = {
            "Pasamanos rolado en espiral",
            "Pasamanos escalonado con esquina rolada (poste y pasamanos de una pieza)",
            "Pasamanos escalonado con esquinas cuadradas (cortes a 45°)",
            "Sin pasamanos (solo postes y barandas)"};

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
        /** Cara ancha al frente y atras (caras angostas a los lados). Solo cuenta en perfiles cuadrados / rectangulares. */
        boolean wide = false;
        double price = 0.0;
        double stockLenCm = 600.0;

        /** Perfil cuadrado o rectangular (al que se le puede escoger la cara que va al frente). */
        boolean boxy() {
            return !round && !solera && !angle;
        }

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

    /** Pieza rolada en espiral (pasamanos rolado o baranda inclinada). */
    static final class Helix {
        /** Radio en planta del eje de la pieza (cm). */
        double radius;
        /** Altura del eje sobre la cara de arriba del escalon, medida en el centro del primer poste (cm). */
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

    /** Pieza de una puerta de la escalera: contorno en el peldaño (x, y), de z0 a z1 desde el piso. */
    static final class DoorPart {
        int step;
        double[][] poly;
        double z0, z1;
        /** StairDoor.PART_* y de cual puerta (StairDoor.BOTTOM / TOP). */
        int part;
        int which;
        boolean round;
    }

    /** Un poste del pasamanos ya acomodado en su escalon. */
    static final class Post {
        /** Escalon (1 = el de abajo) en el que se para. */
        int step;
        /** Poste del final: en la esquina de enfrente del ultimo escalon (ahi termina el pasamanos). */
        boolean endPost;
        /** 0 = poste de la esquina; entre 0 y 1 = poste intermedio sobre el frente del escalon. */
        double frac;
        /** Seccion en coordenadas del peldaño. */
        double[][] poly;
        /**
         * Tramos {de, a, puntaAbajoInclinada, puntaArribaInclinada} respecto a la cara de arriba de su escalon. Las
         * puntas inclinadas (1.0) siguen la inclinacion de la baranda / pasamanos rolado: suben 'slope' cm por cada cm
         * a lo ancho del poste (en el sentido en que sube la escalera), medido desde el centro del poste.
         */
        final List<double[]> segs = new ArrayList<>();
        /** Inclinacion (tangente) de la baranda en el radio del poste. */
        double slope;
        /** Centro del poste: angulo en planta (rad) para la vista de lado y la planta. */
        double planAngle;
        double radius;
    }

    /**
     * Tramo corto recto de baranda inclinada entre dos postes (cuando la baranda es mas angosta que los postes).
     * Coordenadas {X, Z, altura desde el piso} (X, Z = planta, igual que roundPieces / steppedPath).
     */
    static final class ShortBar {
        /** Eje en cada punta (ya contra la cara del poste). */
        double[] a;
        double[] b;
        /** Contorno de la seccion en cada punta: cortes a plomo que empatan contra las caras de los postes. */
        double[][] ringA;
        double[][] ringB;
        boolean round;
        /** Hilera (0 = la de abajo). */
        int row;
        /** Largo por la punta larga (cm), inclinacion y angulo en planta contra la cara de cada poste (grados). */
        double length;
        double slopeDeg;
        double planDegA;
        double planDegB;
    }

    static final class Data {
        /** Giro entre peldaños y traslape (radianes). */
        double turnRad;
        double overlapRad;
        int steps;

        // ---- Poste de union (en la esquina trasera de cada escalon, del 2 en adelante) ----
        boolean linkOn;
        Mat link;
        double[][] linkPoly;
        double linkTopOff;
        double linkBotOff;
        double linkLen;

        // ---- Pasamanos ----
        boolean railOn;
        /** 0 = rolado, 1 = escalonado redondeado, 2 = escalonado a 45°. */
        int style;
        /** Sin pasamanos: postes y barandas como con el rolado, pero sin el pasamanos de arriba. */
        boolean noHand;
        Mat post;
        Mat bar;
        Mat hand;
        double heightCm;
        /** Poste de la esquina (como en la version anterior): seccion y tramos del de los escalones 2 en adelante. */
        double[][] postPoly;
        final List<double[]> postSegs = new ArrayList<>();
        /** Todos los postes (esquinas e intermedios) de todos los escalones. */
        final List<Post> posts = new ArrayList<>();
        /** Postes intermedios por escalon (los que si cupieron). */
        int midPosts;
        /**
         * El pasamanos termina justo al final del ultimo escalon: ahi va un poste mas (el del final), en la esquina de
         * enfrente del ultimo escalon (espejo del poste de la esquina). Escalonado con esquina rolada: largo del tramo
         * horizontal de la ultima pieza y su largo desarrollado.
         */
        double pieceHorizLast;
        double handLenLast;
        double chordLast;
        /** Poste de la esquina en el peldaño: cara de afuera (radio), cara del lado (tau), medidas y margen. */
        double postRo, postT0, postRad, postTan, postIns;
        /** Peldaño (para acomodar las puertas): R, seno y coseno del medio angulo y pendiente del lado. */
        double cornR, cornS, cornC, cornKS;
        /** Puertas de la escalera (al inicio y / o arriba) y sus piezas ya acomodadas en su peldaño. */
        final List<StairDoor.Door> doors = new ArrayList<>();
        final List<DoorPart> doorParts = new ArrayList<>();
        /** true = postes enteros (solera por fuera, esquina rolada o barandas en tramos cortos). */
        boolean wholePosts;
        /** true = baranda mas angosta que los postes: tramos cortos rectos de poste a poste (sin rolar). */
        boolean shortBars;
        /** Hileras de barandas inclinadas (roladas o en tramos cortos). */
        int barRows;
        final List<ShortBar> shortList = new ArrayList<>();
        double postR;
        double postBeta;
        double extRad;
        /** Pasamanos rolado (estilo 0) o datos de la seccion para los escalonados. */
        Helix handrail;
        /** Escalonado: radio de doblez (redondeado), largo de cada tramo horizontal (al eje) y desarrollado total. */
        double bendRadius;
        double chordLen;
        double handLen;
        double handW;
        double handV;
        boolean handRound;
        final List<Helix> bars = new ArrayList<>();
        double risePerRad;
        double pitchPerTurnCm;
        String info = "";

        final List<Stock> stocks = new ArrayList<>();

        /** Angulo en planta del centro del poste de la esquina del escalon i (el escalon 1 empieza en -90°). */
        double cornerAngle(int i) {
            return Math.toRadians(-90.0) + (i - 1) * turnRad - postBeta;
        }

        /** Angulo en planta del centro del poste del final (esquina de enfrente del ultimo escalon). */
        double endAngle() {
            return Math.toRadians(-90.0) + (steps - 1) * turnRad + postBeta;
        }

        /** Donde empieza y donde termina el pasamanos rolado y las barandas roladas (angulos en planta). */
        double railStartAngle() {
            return cornerAngle(1) - extRad;
        }

        double railEndAngle() {
            return endAngle() + extRad;
        }

        /** Parte de abajo del pasamanos (desde el piso) en el angulo a (rolado) o sobre el escalon i (escalonado). */
        double handBottomAt(double a, int i, double rise) {
            if (style == 0) return rise + heightCm - handV + (a - cornerAngle(1)) * risePerRad;
            return i * rise + heightCm - handV;
        }

        /** Esquina rolada: tramo vertical (de la cara del escalon al eje del horizontal) y tramo horizontal (cm). */
        double pieceVert;
        double pieceHoriz;
        double pieceBase;

        /**
         * Esquina rolada (estilo 1): una pieza por escalon, eje como puntos {X, Z, altura}: abajo del poste, esquina
         * de arriba y punta del horizontal (que topa contra el costado del poste siguiente).
         */
        List<List<double[]>> roundPieces(double rise) {
            List<List<double[]>> out = new ArrayList<>();
            for (int i = 1; i <= steps; i++) {
                double a = cornerAngle(i);
                double x0 = postR * Math.cos(a);
                double z0 = postR * Math.sin(a);
                // La ultima pieza va hacia el poste del final (en el mismo escalon).
                double a2 = i < steps ? a + turnRad : endAngle();
                double ph = i < steps ? pieceHoriz : pieceHorizLast;
                double x1 = postR * Math.cos(a2);
                double z1 = postR * Math.sin(a2);
                double cl = Math.max(1e-6, Math.hypot(x1 - x0, z1 - z0));
                double ex = x0 + (x1 - x0) / cl * ph;
                double ez = z0 + (z1 - z0) / cl * ph;
                double yb = i * rise + pieceBase;
                double yt = yb + pieceVert;
                List<double[]> p = new ArrayList<>();
                p.add(new double[]{x0, z0, yb});
                p.add(new double[]{x0, z0, yt});
                p.add(new double[]{ex, ez, yt});
                out.add(p);
            }
            return out;
        }

        /**
         * Pasamanos escalonado: eje como lista de puntos {X, Z, altura desde el piso} (X, Z = planta). Los tramos
         * horizontales van de poste a poste (en linea recta) y suben en vertical en cada poste.
         */
        List<double[]> steppedPath(double rise) {
            List<double[]> p = new ArrayList<>();
            double hc = heightCm - handV / 2.0;
            for (int i = 1; i <= steps; i++) {
                double a = cornerAngle(i);
                double x = postR * Math.cos(a);
                double z = postR * Math.sin(a);
                if (i > 1) p.add(new double[]{x, z, (i - 1) * rise + hc});
                p.add(new double[]{x, z, i * rise + hc});
            }
            // Tramo horizontal del ultimo escalon, hasta el poste del final.
            double ae = endAngle();
            p.add(new double[]{postR * Math.cos(ae), postR * Math.sin(ae), steps * rise + hc});
            return p;
        }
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
                           boolean solera, boolean angle, boolean wide, double price, double stockLenM) {
        Mat t = new Mat();
        t.wide = wide;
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
                m.helLinkRound, m.helLinkSolera, m.helLinkAngle, m.helLinkWide,
                m.helLinkPrice, m.frameStockLenM);
    }

    static Mat postMat(ProjectModel m) {
        return mat(m.helPostProfileName, m.helPostGauge, m.helPostDesc, m.helPostSideAIn, m.helPostSideBIn,
                m.helPostRound, m.helPostSolera, m.helPostAngle, m.helPostWide,
                m.helPostPrice, m.frameStockLenM);
    }

    static Mat barMat(ProjectModel m) {
        return mat(m.helBarProfileName, m.helBarGauge, m.helBarDesc, m.helBarSideAIn, m.helBarSideBIn,
                m.helBarRound, m.helBarSolera, m.helBarAngle, m.helBarWide,
                m.helBarPrice, m.frameStockLenM);
    }

    static Mat handMat(ProjectModel m) {
        return mat(m.helHandProfileName, m.helHandGauge, m.helHandDesc, m.helHandSideAIn, m.helHandSideBIn,
                m.helHandRound, m.helHandSolera, m.helHandAngle, m.helHandWide,
                m.helHandPrice, m.frameStockLenM);
    }

    /**
     * Medidas de un poste vertical: {hacia afuera (radial), a lo ancho (tangencial)}. Lo que se ve de frente (desde
     * afuera de la escalera) es lo tangencial: con "cara ancha" el lado mayor del perfil queda a lo ancho.
     */
    private static double[] postDims(Mat t) {
        if (t.round) return new double[]{t.sideA, t.sideA};
        if (t.solera) return new double[]{t.sideB, t.sideA}; // ancho hacia afuera, grosor a lo ancho
        if (t.wide && t.boxy()) {
            return new double[]{Math.min(t.sideA, t.sideB), Math.max(t.sideA, t.sideB)};
        }
        return new double[]{t.sideA, t.sideB};
    }

    private static String len(ProjectModel m, double cm) {
        return LocalizationHelper.formatShortLength(cm, m.unitSystem);
    }

    // ------------------------------------------------------------------
    // Esquina trasera del frente del peldaño
    // ------------------------------------------------------------------

    /** Datos del peldaño (o de un radio cualquiera) para acomodar postes. */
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

    /** Seccion de un poste centrado en (radio rc, angulo beta del peldaño), con caras hacia afuera y a lo ancho. */
    private static double[][] sectionAt(Mat t, double rc, double beta, double rad, double tan) {
        Corner k = new Corner();
        k.s = Math.sin(beta);
        k.c = Math.cos(beta);
        return postSection(k, t, rc + rad / 2.0, -tan / 2.0, rad, tan);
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
            int sel = Math.max(0, Math.min(3, m.helHandStyle));
            d.noHand = sel == 3;
            d.style = d.noHand ? 0 : sel;
            d.hand = handMat(m);
            // Esquina rolada: postes y pasamanos son el mismo material (el del pasamanos).
            d.post = (d.style == 1) ? d.hand : postMat(m);
            d.bar = barMat(m);
            double H = Math.max(30.0, Math.min(150.0, m.helRailHeightCm));
            boolean stepped = d.style != 0;
            if (stepped) H = Math.max(H, rise + 30.0);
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
            d.postRo = pl[0];
            d.postT0 = pl[1];
            d.postRad = prad;
            d.postTan = ptan;
            d.postIns = ins;
            d.cornR = k.R;
            d.cornS = k.s;
            d.cornC = k.c;
            d.cornKS = k.kS;
            double[] pc = k.pt(pl[0] - prad / 2.0, pl[1] + ptan / 2.0);
            d.postR = Math.hypot(pc[0], pc[1]);
            d.postBeta = Math.atan2(pc[0], pc[1]);
            d.extRad = stepped ? 0.0 : (ptan / 2.0) / Math.max(1.0, d.postR);

            // Seccion del pasamanos (descansa sobre los postes).
            Mat h = d.hand;
            double hw;
            double hv;
            if (d.style == 1) {
                // La misma pieza: lo que hacia afuera mide el poste, mide el horizontal; lo que mide a lo ancho el
                // poste, queda en vertical despues del doblez.
                hw = prad;
                hv = ptan;
            } else if (h.round) {
                hw = h.sideA;
                hv = h.sideA;
            } else if (h.solera) {
                hw = h.sideB;
                hv = h.sideA;
            } else if (h.wide) {
                // Cara ancha al frente: el lado mayor queda vertical (se ve desde afuera).
                hw = Math.min(h.sideA, h.sideB);
                hv = Math.max(h.sideA, h.sideB);
            } else {
                hw = Math.max(h.sideA, h.sideB);
                hv = Math.min(h.sideA, h.sideB);
            }
            if (d.noHand) hv = 0.0; // sin pasamanos: los postes llegan a la altura del barandal
            d.handW = hw;
            d.handV = hv;
            d.handRound = h.round;
            // Del poste de la esquina del primer escalon al poste del final (esquina de enfrente del ultimo escalon).
            double sweep = (n - 1) * d.turnRad + 2.0 * d.postBeta + 2.0 * d.extRad;
            d.chordLast = 2.0 * d.postR * Math.sin(Math.max(1e-4, d.postBeta));
            if (d.noHand) {
                d.handrail = null;
            } else if (!stepped) {
                d.handrail = helix(d, d.postR, H - hv / 2.0, hw, hv, h.round, sweep);
            } else if (d.style == 1) {
                d.chordLen = 2.0 * d.postR * Math.sin(d.turnRad / 2.0);
                // Radio de rolado de la esquina: 1.5 veces el perfil, sin pasar de lo que permite la altura del escalon
                // (el horizontal debe topar contra la parte recta del poste siguiente).
                double bmax = Math.max(1.0, Math.min(rise - hv - 1.0, d.chordLen / 3.0));
                d.bendRadius = Math.max(1.0, Math.min(bmax, Math.max(2.5, 1.5 * Math.max(prad, ptan))));
                d.pieceBase = base;
                d.pieceVert = (H - hv / 2.0) - base;
                d.pieceHoriz = Math.max(d.bendRadius + 1.0, d.chordLen - ptan / 2.0);
                d.handLen = (d.pieceVert - d.bendRadius) + Math.PI / 2.0 * d.bendRadius + (d.pieceHoriz - d.bendRadius);
                // Ultima pieza: el horizontal topa contra el poste del final.
                d.pieceHorizLast = Math.max(d.bendRadius + 1.0, d.chordLast - ptan / 2.0);
                d.handLenLast = (d.pieceVert - d.bendRadius) + Math.PI / 2.0 * d.bendRadius + (d.pieceHorizLast - d.bendRadius);
            } else {
                d.chordLen = 2.0 * d.postR * Math.sin(d.turnRad / 2.0);
                d.bendRadius = 0.0;
                d.handLen = (n - 1) * d.chordLen + d.chordLast + (n - 1) * rise;
            }

            // Barandas inclinadas (suben con la escalera).
            Mat b = d.bar;
            double bw;
            double bv;
            if (b.round) {
                bw = b.sideA;
                bv = b.sideA;
            } else if (b.solera) {
                bw = b.sideA;
                bv = b.sideB; // solera de canto: el ancho va vertical
            } else if (b.wide) {
                // Cara ancha al frente y atras: el lado mayor va vertical (se ve desde afuera).
                bw = Math.min(b.sideA, b.sideB);
                bv = Math.max(b.sideA, b.sideB);
            } else {
                bw = Math.max(b.sideA, b.sideB);
                bv = Math.min(b.sideA, b.sideB);
            }
            // Baranda mas angosta (hacia afuera) que el poste: la baranda ya no puede pasar entera por el centro de los
            // postes (el poste cortado quedaria volado sobre ella). Los postes van enteros y la baranda en tramos cortos.
            d.shortBars = !b.solera && d.style != 1 && bw < prad - 0.01;
            // Con esquina rolada el poste es parte de la pieza doblada: no se corta; las barandas pasan por fuera.
            d.wholePosts = b.solera || d.style == 1 || d.shortBars;
            boolean outside = b.solera || d.style == 1;
            double barR = outside ? d.postR + prad / 2.0 + bw / 2.0 : d.postR;
            // Lo mas alto que pueden ir las barandas (debajo del pasamanos en todo su recorrido).
            double railTop = stepped ? H - hv - rise : H - hv;
            int kb = Math.max(0, Math.min(10, m.helRailBars));
            while (kb > 0 && !d.wholePosts && (railTop - base - kb * bv) / (kb + 1) < 2.0) kb--;
            while (kb > 0 && d.wholePosts && (railTop - kb * bv) / (kb + 1) < 1.0) kb--;
            d.barRows = kb;
            double[] offs = new double[kb];
            for (int j = 0; j < kb; j++) offs[j] = (j + 1) * railTop / (kb + 1);
            if (!d.shortBars) {
                for (int j = 0; j < kb; j++) d.bars.add(helix(d, barR, offs[j], bw, bv, b.round, sweep));
            }

            // Postes intermedios: repartidos parejo sobre el frente de cada escalon (del poste de la esquina al
            // siguiente), con al menos 5 cm libres entre poste y poste.
            double spanFront = d.chordLen > 0.0 ? d.chordLen : 2.0 * d.postR * Math.sin(d.turnRad / 2.0);
            int mid = Math.max(0, Math.min(6, m.helMidPosts));
            while (mid > 0 && (spanFront - (mid + 1) * ptan) / (mid + 1) < 5.0) mid--;
            d.midPosts = mid;

            // Poste del final: la fraccion del giro del ultimo escalon donde queda (esquina de enfrente).
            double fEnd = 2.0 * d.postBeta / Math.max(1e-6, d.turnRad);
            for (int i = 1; i <= n; i++) {
                boolean lastStep = i == n;
                // Todos los escalones llevan sus intermedios (el pasamanos llega al final del ultimo); el ultimo
                // escalon ademas lleva el poste del final.
                int perStep = mid + (lastStep ? 1 : 0);
                for (int q = 0; q <= perStep; q++) {
                    if (d.style == 1 && q == 0) continue; // la esquina es la pieza rolada
                    boolean isEnd = lastStep && q == mid + 1;
                    double f = isEnd ? fEnd : (lastStep ? fEnd * q / (mid + 1) : (double) q / (mid + 1));
                    Post p = new Post();
                    p.step = i;
                    p.frac = f;
                    p.endPost = isEnd;
                    double beta = d.postBeta - f * d.turnRad;
                    double rc = d.postR;
                    if (q == 0) {
                        p.poly = d.postPoly;
                    } else if (isEnd) {
                        // Espejo del poste de la esquina: a ras de la orilla de enfrente del escalon.
                        p.poly = mirrorX(d.postPoly);
                        beta = -d.postBeta;
                    } else {
                        if (stepped) {
                            // Debajo del tramo recto del pasamanos (cuerda entre los dos postes de la esquina, o entre
                            // el ultimo poste de la esquina y el del final).
                            double bm = lastStep ? 0.0 : d.postBeta - d.turnRad / 2.0;
                            double hh = lastStep ? d.postBeta : d.turnRad / 2.0;
                            rc = d.postR * Math.cos(hh) / Math.max(0.2, Math.cos(beta - bm));
                        }
                        // Sin salirse del frente del escalon.
                        double lim;
                        if (m.helFrontCurved) {
                            lim = R - ins - prad / 2.0;
                        } else {
                            lim = (R * Math.cos(half) - ins) / Math.max(0.2, Math.cos(beta)) - prad / 2.0
                                    - (ptan / 2.0) * Math.abs(Math.tan(beta));
                        }
                        rc = Math.min(rc, lim);
                        p.poly = sectionAt(d.post, rc, beta, prad, ptan);
                    }
                    p.radius = rc;
                    p.planAngle = Math.toRadians(-90.0) + (i - 1) * d.turnRad - beta;
                    p.slope = d.risePerRad / Math.max(1.0, rc);
                    // Arriba del poste: por debajo del pasamanos (rolado: inclinado como el pasamanos; escalonado: plano).
                    double top;
                    if (!stepped) top = H - hv + rise * f;
                    else if (q == 0 && i > 1) top = H - hv - rise;
                    else top = H - hv;
                    double topCut = stepped ? 0.0 : 1.0;
                    if (d.wholePosts || kb == 0) {
                        p.segs.add(new double[]{base, top, 0.0, topCut});
                    } else {
                        // Tramos entre baranda y baranda: cada punta empata contra la cara inclinada de la baranda.
                        double z = base;
                        double botCut = 0.0;
                        for (int j = 0; j < kb; j++) {
                            double oj = offs[j] + rise * f;
                            p.segs.add(new double[]{z, oj - bv / 2.0, botCut, 1.0});
                            z = oj + bv / 2.0;
                            botCut = 1.0;
                        }
                        p.segs.add(new double[]{z, top, 1.0, topCut});
                    }
                    if ((q == 0 || (d.style == 1 && q == 1)) && i == Math.min(2, n)) {
                        d.postSegs.clear();
                        d.postSegs.addAll(p.segs);
                    }
                    d.posts.add(p);
                }
            }
            if (d.shortBars && kb > 0) buildShortBars(d, offs, rise, bw, bv, b.round);
            buildDoors(m, d, k, rise);
        }
        buildStocksAndInfo(m, d);
        if (!d.doors.isEmpty()) {
            d.stocks.addAll(StairDoor.stocks(m, d.doors));
            d.info = (d.info.isEmpty() ? "" : d.info + "\n") + StairDoor.summary(d.doors);
        }
        return d;
    }

    /** Contorno en espejo (x = -x), en el mismo sentido de giro. */
    private static double[][] mirrorX(double[][] p) {
        double[][] o = new double[p.length][];
        for (int i = 0; i < p.length; i++) {
            double[] q = p[p.length - 1 - i];
            o[i] = new double[]{-q[0], q[1]};
        }
        return o;
    }

    // ------------------------------------------------------------------
    // Puertas: al inicio (orilla del primer escalon) y / o arriba (orilla de enfrente del ultimo escalon)
    // ------------------------------------------------------------------

    /**
     * Puertas de la helicoidal: van a lo largo de la orilla del escalon, a ras del primer poste (abajo) o del poste
     * del final (arriba), del tubo central al poste con 1/8" de luz. Abajo las bisagras van en el poste o en el tubo;
     * arriba solo en el poste del final.
     */
    private static void buildDoors(ProjectModel m, Data d, Corner k, double rise) {
        if (!m.stairDoorBottom && !m.stairDoorTop) return;
        double g = StairDoor.GAP_CM;
        double rho = GeometryEngine.HEL_POLE_OD_CM / 2.0;
        double rIn = rho + g;
        double rOut = d.postRo - d.postRad - g;
        double width = rOut - rIn;
        double depth = Math.max(0.3, m.doorSpec().depthCm);
        int n = d.steps;
        for (int which = 0; which <= 1; which++) {
            if (which == StairDoor.BOTTOM ? !m.stairDoorBottom : !m.stairDoorTop) continue;
            int step = which == StairDoor.BOTTOM ? 1 : n;
            double tread = step * rise;
            double top;
            if (d.style == 0) {
                double a = which == StairDoor.BOTTOM ? d.railStartAngle()
                        : d.railEndAngle() - depth / Math.max(1.0, d.postR);
                top = d.handBottomAt(a, step, rise);
            } else {
                top = d.handBottomAt(0.0, step, rise);
            }
            double z0 = tread + g;
            double hgt = top - g - z0;
            int want = which == StairDoor.BOTTOM ? m.stairDoorHingeBottom : m.stairDoorHingeTop;
            boolean onPost = which == StairDoor.TOP || want >= 0;
            String on = onPost ? (which == StairDoor.BOTTOM ? "el primer poste del pasamanos" : "el poste del final del pasamanos")
                    : "el tubo central";
            StairDoor.Door dr = StairDoor.build(m, which, width, hgt, onPost ? 1 : 0, on);
            if (dr == null) continue;
            d.doors.add(dr);
            boolean mirror = which == StairDoor.TOP;
            for (StairDoor.Box b : dr.boxes) {
                double[][] uw = {{b.u0, b.w0}, {b.u1, b.w0}, {b.u1, b.w1}, {b.u0, b.w1}};
                double[][] poly = new double[4][];
                for (int i = 0; i < 4; i++) {
                    double r = rIn + uw[i][0];
                    double tau = k.tauSide(r) + d.postIns + uw[i][1];
                    double[] pt = k.pt(r, tau);
                    if (mirror) pt[0] = -pt[0];
                    poly[mirror ? 3 - i : i] = pt;
                }
                DoorPart dp = new DoorPart();
                dp.step = step;
                dp.poly = poly;
                dp.z0 = z0 + b.v0;
                dp.z1 = z0 + b.v1;
                dp.part = b.part;
                dp.which = which;
                dp.round = b.round;
                d.doorParts.add(dp);
            }
        }
    }

    // ------------------------------------------------------------------
    // Barandas en tramos cortos rectos (baranda mas angosta que los postes)
    // ------------------------------------------------------------------

    /** Punto del peldaño i (x a lo ancho, y hacia afuera) en planta {X, Z} (igual que la vista 3D). */
    static double[] toPlan(Data d, int step, double x, double y) {
        double phi = Math.toRadians(-90.0) + (step - 1) * d.turnRad;
        double sp = Math.sin(phi);
        double cp = Math.cos(phi);
        return new double[]{x * sp + y * cp, -x * cp + y * sp};
    }

    private static double[][] planPoly(Data d, Post p) {
        double[][] o = new double[p.poly.length][];
        for (int i = 0; i < p.poly.length; i++) o[i] = toPlan(d, p.step, p.poly[i][0], p.poly[i][1]);
        return o;
    }

    /**
     * Cruces de la recta (ox, oz) + s (dx, dz) con las orillas de un poligono. Devuelve el mayor s (salida) o el menor
     * (entrada); NaN si no lo cruza. edgeOut[0] = orilla que cruza (si no es null).
     */
    private static double cross(double[][] poly, double ox, double oz, double dx, double dz, boolean wantMax,
                                int[] edgeOut) {
        double best = Double.NaN;
        int n = poly.length;
        for (int i = 0; i < n; i++) {
            double[] p = poly[i];
            double[] q = poly[(i + 1) % n];
            double ex = q[0] - p[0];
            double ez = q[1] - p[1];
            double den = dx * ez - dz * ex;
            if (Math.abs(den) < 1e-9) continue;
            double wx = p[0] - ox;
            double wz = p[1] - oz;
            double s = (wx * ez - wz * ex) / den;
            double u = (wx * dz - wz * dx) / den;
            if (u < -1e-6 || u > 1.0 + 1e-6) continue;
            if (Double.isNaN(best) || (wantMax ? s > best : s < best)) {
                best = s;
                if (edgeOut != null) edgeOut[0] = i;
            }
        }
        return best;
    }

    /** Angulo en planta (grados) entre la baranda (dx, dz) y la perpendicular a la cara del poste que corta. */
    private static double faceAngle(double[][] poly, int edge, double dx, double dz) {
        if (edge < 0) return 0.0;
        double[] p = poly[edge];
        double[] q = poly[(edge + 1) % poly.length];
        double el = Math.hypot(q[0] - p[0], q[1] - p[1]);
        if (el < 1e-9) return 0.0;
        double cr = Math.abs(dx * (q[1] - p[1]) - dz * (q[0] - p[0])) / el;
        return Math.toDegrees(Math.acos(Math.min(1.0, cr)));
    }

    private static void buildShortBars(Data d, double[] offs, double rise, double bw, double bv, boolean round) {
        List<Post> order = new ArrayList<>(d.posts);
        java.util.Collections.sort(order, (x, y) -> Double.compare(x.planAngle, y.planAngle));
        // Seccion (perpendicular al eje): e = hacia afuera / adentro, v = de canto (perpendicular en el plano vertical).
        double[][] sec;
        if (round) {
            int nf = 12;
            sec = new double[nf][];
            for (int i = 0; i < nf; i++) {
                double a = 2.0 * Math.PI * i / nf;
                sec[i] = new double[]{bw / 2.0 * Math.cos(a), bw / 2.0 * Math.sin(a)};
            }
        } else {
            sec = new double[][]{{-bw / 2.0, -bv / 2.0}, {bw / 2.0, -bv / 2.0}, {bw / 2.0, bv / 2.0}, {-bw / 2.0, bv / 2.0}};
        }
        for (int k = 0; k + 1 < order.size(); k++) {
            Post p0 = order.get(k);
            Post p1 = order.get(k + 1);
            if (p0.poly == null || p1.poly == null) continue;
            double[][] g0 = planPoly(d, p0);
            double[][] g1 = planPoly(d, p1);
            double[] c0 = {p0.radius * Math.cos(p0.planAngle), p0.radius * Math.sin(p0.planAngle)};
            double[] c1 = {p1.radius * Math.cos(p1.planAngle), p1.radius * Math.sin(p1.planAngle)};
            double L = Math.hypot(c1[0] - c0[0], c1[1] - c0[1]);
            if (L < 0.5) continue;
            double dx = (c1[0] - c0[0]) / L;
            double dz = (c1[1] - c0[1]) / L;
            double nx = -dz;
            double nz = dx;
            // Caras de los postes contra las que topa el eje (para el angulo en planta de cada punta).
            int[] e0 = {-1};
            int[] e1 = {-1};
            cross(g0, c0[0], c0[1], dx, dz, true, e0);
            cross(g1, c0[0], c0[1], dx, dz, false, e1);
            double planA = faceAngle(g0, e0[0], dx, dz);
            double planB = faceAngle(g1, e1[0], dx, dz);
            for (int j = 0; j < offs.length; j++) {
                double h0 = p0.step * rise + offs[j] + rise * p0.frac;
                double h1 = p1.step * rise + offs[j] + rise * p1.frac;
                double tanA = (h1 - h0) / L;
                double cosA = 1.0 / Math.sqrt(1.0 + tanA * tanA);
                double sinA = tanA * cosA;
                ShortBar sb = new ShortBar();
                sb.round = round;
                sb.row = j;
                sb.slopeDeg = Math.toDegrees(Math.atan(tanA));
                sb.planDegA = planA;
                sb.planDegB = planB;
                sb.ringA = new double[sec.length + 1][];
                sb.ringB = new double[sec.length + 1][];
                double longest = 0.0;
                for (int q = 0; q <= sec.length; q++) {
                    double e = q < sec.length ? sec[q][0] : 0.0;
                    double v = q < sec.length ? sec[q][1] : 0.0;
                    double ox = c0[0] + nx * e - dx * v * sinA;
                    double oz = c0[1] + nz * e - dz * v * sinA;
                    double oh = h0 + v * cosA;
                    double sa = cross(g0, ox, oz, dx, dz, true, null);
                    double sbb = cross(g1, ox, oz, dx, dz, false, null);
                    if (Double.isNaN(sa)) sa = 0.0;
                    if (Double.isNaN(sbb)) sbb = L;
                    if (sbb < sa) sbb = sa;
                    double[] pa = {ox + dx * sa, oz + dz * sa, oh + sa * tanA};
                    double[] pb = {ox + dx * sbb, oz + dz * sbb, oh + sbb * tanA};
                    if (q < sec.length) {
                        sb.ringA[q] = pa;
                        sb.ringB[q] = pb;
                        longest = Math.max(longest, (sbb - sa) / cosA);
                    } else {
                        sb.a = pa;
                        sb.b = pb;
                    }
                }
                // El ultimo lugar del anillo era el eje: se quita del contorno.
                sb.ringA = java.util.Arrays.copyOf(sb.ringA, sec.length);
                sb.ringB = java.util.Arrays.copyOf(sb.ringB, sec.length);
                sb.length = longest;
                d.shortList.add(sb);
            }
        }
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

    /** Inclinacion (grados) de las barandas y del pasamanos rolado, en el radio de los postes. */
    static double slopeDeg(Data d) {
        return Math.toDegrees(Math.atan(d.risePerRad / Math.max(1.0, d.postR)));
    }

    // ------------------------------------------------------------------
    // Piezas de cada poste (para la lista de cortes)
    // ------------------------------------------------------------------

    /** Tramo de poste ya clasificado: largo y como se corta en cada punta. */
    private static final class PostPiece {
        double len;
        String bot;
        String top;
        String what;
        int qty;
    }

    private static List<PostPiece> postPieces(ProjectModel m, Data d) {
        List<PostPiece> out = new ArrayList<>();
        double sl = slopeDeg(d);
        boolean stepped = d.style != 0;
        String cutSlope = String.format(Locale.US, "%.1f° tubo (%.1f° tronz.)", 90.0 - sl, sl);
        for (Post p : d.posts) {
            for (int s = 0; s < p.segs.size(); s++) {
                double[] sg = p.segs.get(s);
                boolean first = s == 0;
                boolean last = s == p.segs.size() - 1;
                String bot = first
                        ? (m.helAngleInverted ? "Abajo: 90° tubo (0° tronz.), parado sobre la cara plana, por dentro de las pestañas"
                        : (p.frac == 0.0 ? "Abajo: 90° tubo (0° tronz.), parado sobre la pestaña en la esquina trasera del escalón"
                        : p.endPost ? "Abajo: 90° tubo (0° tronz.), parado sobre la pestaña en la esquina de enfrente del último escalón"
                        : "Abajo: 90° tubo (0° tronz.), parado sobre la pestaña del frente del escalón"))
                        : "Abajo: " + cutSlope + ", contra la baranda inclinada";
                String top;
                if (!last) {
                    top = "Arriba: " + cutSlope + ", contra la baranda inclinada";
                } else if (stepped) {
                    top = (p.frac == 0.0 && p.step > 1)
                            ? "Arriba: 90° tubo (0° tronz.), por debajo de la esquina del pasamanos"
                            : "Arriba: 90° tubo (0° tronz.), por debajo del tramo recto del pasamanos";
                } else {
                    top = "Arriba: " + cutSlope + ", por debajo del pasamanos";
                }
                String what = (p.frac == 0.0 ? "Poste de la esquina" : p.endPost
                        ? "Poste del final (ahí termina el pasamanos, al final del último escalón)" : "Poste intermedio")
                        + (p.segs.size() > 1 ? String.format(Locale.US, ", tramo %d de %d (de abajo hacia arriba)", s + 1, p.segs.size())
                        : (d.shortBars && !d.shortList.isEmpty()
                        ? ", entero; las barandas van en tramos cortos de poste a poste"
                        : (d.wholePosts && !d.bars.isEmpty()
                        ? (d.bar.solera ? ", entero; las soleras pasan por fuera" : ", entero; las barandas pasan por fuera")
                        : ", entero")));
                double ln = sg[1] - sg[0];
                PostPiece hit = null;
                for (PostPiece q : out) {
                    if (Math.abs(q.len - ln) < 0.05 && q.bot.equals(bot) && q.top.equals(top) && q.what.equals(what)) hit = q;
                }
                if (hit == null) {
                    hit = new PostPiece();
                    hit.len = ln;
                    hit.bot = bot;
                    hit.top = top;
                    hit.what = what;
                    out.add(hit);
                }
                hit.qty++;
            }
        }
        return out;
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
            Stock sp = new Stock();
            sp.title = d.style == 1 ? "Pasamanos y postes (esquina rolada)" : "Postes del pasamanos";
            sp.profileDesc = d.post.full();
            for (Post p : d.posts) {
                for (double[] sg : p.segs) sp.pieces.add(sg[1] - sg[0]);
            }
            if (d.style == 1) {
                for (int i = 0; i < n - 1; i++) sp.pieces.add(d.handLen);
                sp.pieces.add(d.handLenLast);
            }
            sp.stockLenCm = d.post.stockLenCm;
            sp.price = d.post.price;
            d.stocks.add(sp);
            if (!d.bars.isEmpty() || !d.shortList.isEmpty()) {
                Stock sb = new Stock();
                sb.title = d.shortBars ? "Barandas inclinadas (tramos cortos rectos)"
                        : (d.bar.solera ? "Soleras inclinadas (roladas)" : "Barandas inclinadas (roladas)");
                sb.profileDesc = d.bar.full();
                for (Helix b : d.bars) sb.pieces.add(b.length);
                for (ShortBar b : d.shortList) sb.pieces.add(b.length);
                sb.stockLenCm = d.bar.stockLenCm;
                sb.price = d.bar.price;
                d.stocks.add(sb);
            }
            Stock sh = new Stock();
            sh.profileDesc = d.hand.full();
            if (d.noHand) {
                sh = null; // sin pasamanos
            } else if (d.style == 1) {
                sh = null; // ya va junto con los postes (mismo material)
            } else if (d.style == 0) {
                sh.title = "Pasamanos (rolado en espiral)";
                sh.pieces.add(d.handrail.length);
            } else {
                sh.title = "Pasamanos escalonado (cortes a 45°)";
                // Tramos horizontales (del primer poste al del final) y verticales (en cada poste de la esquina).
                for (int i = 0; i < n - 1; i++) {
                    sh.pieces.add(d.chordLen + d.handV / 2.0 + (i == 0 ? 0.0 : d.handV / 2.0));
                    sh.pieces.add(m.helRiseCm + d.handV);
                }
                sh.pieces.add(d.chordLast + d.handV / 2.0);
            }
            if (sh != null) {
                sh.stockLenCm = d.hand.stockLenCm;
                sh.price = d.hand.price;
                d.stocks.add(sh);
            }

            int nPosts = d.posts.size() + (d.style == 1 ? n : 0);
            if (info.length() > 0) info.append("\n");
            info.append(String.format(Locale.US, "%s a %s sobre cada escalón | %d postes (%d por escalón entre esquinas)%s | %d %s",
                    HAND_STYLES[d.noHand ? 3 : d.style], len(m, d.heightCm), nPosts, d.midPosts,
                    (!d.posts.isEmpty() && d.posts.get(0).segs.size() > 1) ? " en tramos" : " enteros",
                    d.barRows, d.bar.solera ? "soleras inclinadas por fuera de los postes"
                            : (d.shortBars ? "hileras de barandas en tramos cortos rectos de poste a poste"
                            : (d.wholePosts ? "barandas inclinadas por fuera de los postes" : "barandas inclinadas"))));
            if (d.noHand) {
                // sin pasamanos: no hay renglon del pasamanos
            } else if (d.style == 0) {
                info.append("\n").append(rollText(m, d, d.handrail, "Pasamanos"));
            } else if (d.style == 1) {
                info.append("\n").append(String.format(Locale.US,
                        "Pasamanos: %d piezas de %s (poste %s + esquina rolada a radio %s + horizontal %s) y la última de %s (horizontal %s, hasta el poste del final), corte recto en ambos extremos",
                        n - 1, len(m, d.handLen), len(m, d.pieceVert), len(m, d.bendRadius), len(m, d.pieceHoriz),
                        len(m, d.handLenLast), len(m, d.pieceHorizLast)));
            } else {
                info.append("\n").append(String.format(Locale.US,
                        "Pasamanos: %d tramos horizontales de %s, el último de %s (hasta el poste del final) y %d verticales de %s al eje, esquinas a 45°",
                        n - 1, len(m, d.chordLen), len(m, d.chordLast), n - 1, len(m, m.helRiseCm)));
            }
            if (!d.bars.isEmpty()) info.append("\n").append(rollText(m, d, d.bars.get(0), d.bar.solera ? "Soleras" : "Barandas"));
            if (!d.shortList.isEmpty()) {
                ShortBar s0 = d.shortList.get(0);
                info.append("\n").append(String.format(Locale.US,
                        "Barandas: %d tramos cortos rectos (sin rolar), puntas a plomo (inclinación %.1f°) y al ángulo en planta de la cara de cada poste. La baranda es más angosta que el poste: para que vaya entera en espiral, el poste tiene que ser igual o más angosto que la baranda.",
                        d.shortList.size(), s0.slopeDeg));
            }
        }
        d.info = info.toString();
    }

    static String rollText(ProjectModel m, Data d, Helix h, String what) {
        return String.format(Locale.US,
                "%s: largo desarrollado %s | rolar a radio %s (radio en planta %s) | inclinación %.1f° | sube %s por vuelta",
                what, len(m, h.length), len(m, h.rollRadius), len(m, h.radius), h.slopeDeg, len(m, d.pitchPerTurnCm));
    }

    /** Texto corto del pasamanos para resumenes (banner y hoja de vista general). */
    static String handShort(ProjectModel m, Data d) {
        if (d.noHand) return "sin pasamanos";
        if (d.style == 0) {
            return String.format(Locale.US, "rolado a radio %s, %.1f°, largo %s",
                    len(m, d.handrail.rollRadius), d.handrail.slopeDeg, len(m, d.handrail.length));
        }
        if (d.style == 1) {
            return String.format(Locale.US, "escalonado con esquina rolada (radio %s), %d piezas de %s y la última de %s",
                    len(m, d.bendRadius), d.steps - 1, len(m, d.handLen), len(m, d.handLenLast));
        }
        return String.format(Locale.US, "escalonado a 45°, %d + %d tramos", d.steps, d.steps - 1);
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
        if (!d.railOn) return;
        int num = 1;
        for (PostPiece pp : postPieces(m, d)) {
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Postes pas.", d.post.profileName, pp.qty, pp.len,
                    pp.bot + " | " + pp.top + " | " + pp.what, 0, 0, 0, 0);
            p.label = "PP" + num;
            p.number = num;
            num++;
            m.cutList.add(p);
        }
        if (!d.shortList.isEmpty()) {
            // Tramos cortos rectos: se agrupan por largo (las hileras de un mismo claro miden lo mismo).
            List<ShortBar> groups = new ArrayList<>();
            List<Integer> qty = new ArrayList<>();
            for (ShortBar sb : d.shortList) {
                int hit = -1;
                for (int g = 0; g < groups.size(); g++) {
                    ShortBar o = groups.get(g);
                    if (Math.abs(o.length - sb.length) < 0.05 && Math.abs(o.slopeDeg - sb.slopeDeg) < 0.05
                            && Math.abs(o.planDegA - sb.planDegA) < 0.05 && Math.abs(o.planDegB - sb.planDegB) < 0.05) hit = g;
                }
                if (hit < 0) {
                    groups.add(sb);
                    qty.add(1);
                } else {
                    qty.set(hit, qty.get(hit) + 1);
                }
            }
            int k = 1;
            for (int g = 0; g < groups.size(); g++) {
                ShortBar sb = groups.get(g);
                String plan = Math.abs(sb.planDegA - sb.planDegB) < 0.05
                        ? String.format(Locale.US, "%.1f° en planta", sb.planDegA)
                        : String.format(Locale.US, "en planta %.1f° (punta de abajo) y %.1f° (punta de arriba)", sb.planDegA, sb.planDegB);
                String desc = String.format(Locale.US,
                        "Tramo corto recto (sin rolar) de poste a poste | Puntas a plomo: %.1f° tubo (%.1f° tronz.) por la inclinación y %s, para empatar contra las caras de los postes | Largo por la punta larga",
                        90.0 - sb.slopeDeg, sb.slopeDeg, plan);
                ProjectModel.CutPiece p = new ProjectModel.CutPiece("Barandas", d.bar.profileName, qty.get(g), sb.length, desc, 0, 0, 0, 0);
                p.label = "B" + k;
                p.number = k;
                k++;
                m.cutList.add(p);
            }
        }
        if (!d.bars.isEmpty()) {
            Helix b = d.bars.get(0);
            String desc = String.format(Locale.US,
                    "Extremos a plomo: %.1f° tubo (%.1f° tronz.) | Rolar a radio %s (en planta %s, inclinación %.1f°, sube %s por vuelta) | %s",
                    90.0 - b.slopeDeg, b.slopeDeg, len(m, b.rollRadius), len(m, b.radius), b.slopeDeg, len(m, d.pitchPerTurnCm),
                    d.bar.solera ? "Solera de canto, entera, por fuera de los postes"
                            : (d.wholePosts ? "Entera, por fuera de los postes" : "Entera; los postes se cortan en tramos entre barandas"));
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Barandas", d.bar.profileName, d.bars.size(), b.length, desc, 0, 0, 0, 0);
            p.label = "B1";
            p.number = 1;
            m.cutList.add(p);
        }
        if (d.noHand) {
            // Sin pasamanos: no hay cortes del pasamanos.
        } else if (d.style == 0) {
            Helix h = d.handrail;
            String desc = String.format(Locale.US,
                    "Extremos a escuadra 90° | Rolar a radio %s (en planta %s, inclinación %.1f°, sube %s por vuelta) | Descansa sobre los postes; agregar lo que pida la roladora para sujetar",
                    len(m, h.rollRadius), len(m, h.radius), h.slopeDeg, len(m, d.pitchPerTurnCm));
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Pasamanos", d.hand.profileName, 1, h.length, desc, 0, 0, 0, 0);
            p.label = "PM1";
            p.number = 1;
            m.cutList.add(p);
        } else if (d.style == 1) {
            String desc = String.format(Locale.US,
                    "Poste y pasamanos de una pieza (una por escalón): sube %s desde la esquina delantera del escalón (al eje del horizontal), se rola 90° a radio %s y sigue %s en horizontal | Corte recto 90° en ambos extremos | El horizontal topa contra el costado del poste siguiente",
                    len(m, d.pieceVert), len(m, d.bendRadius), len(m, d.pieceHoriz));
            int pmNum = 1;
            if (n > 1) {
                ProjectModel.CutPiece p = new ProjectModel.CutPiece("Pasamanos", d.hand.profileName, n - 1, d.handLen, desc, 0, 0, 0, 0);
                p.label = "PM1";
                p.number = 1;
                m.cutList.add(p);
                pmNum = 2;
            }
            String dl = String.format(Locale.US,
                    "Última pieza (último escalón): sube %s desde la esquina delantera, se rola 90° a radio %s y sigue %s en horizontal | Corte recto 90° en ambos extremos | El horizontal topa contra el costado del poste del final",
                    len(m, d.pieceVert), len(m, d.bendRadius), len(m, d.pieceHorizLast));
            ProjectModel.CutPiece pl = new ProjectModel.CutPiece("Pasamanos", d.hand.profileName, 1, d.handLenLast, dl, 0, 0, 0, 0);
            pl.label = "PM" + pmNum;
            pl.number = pmNum;
            m.cutList.add(pl);
        } else {
            // Esquinas cuadradas: tramos con inglete (45°). Largo en la punta larga; al eje = largo menos medio grosor por inglete.
            double hv = d.handV;
            String note = " | Largo en la punta larga (al eje: %s)";
            List<Object[]> rows = new ArrayList<>();
            // Del primer poste al poste del final: horizontal, vertical en cada poste de la esquina, ... y el ultimo
            // horizontal (hasta el poste del final).
            rows.add(new Object[]{1, d.chordLen + hv / 2.0, "Primer tramo horizontal: inicio a escuadra 90°, final a 45° (inglete)" + String.format(Locale.US, note, len(m, d.chordLen))});
            if (n - 2 > 0) {
                rows.add(new Object[]{n - 2, d.chordLen + hv, "Tramo horizontal: 45° (inglete) en ambos extremos" + String.format(Locale.US, note, len(m, d.chordLen))});
            }
            rows.add(new Object[]{n - 1, m.helRiseCm + hv, "Tramo vertical (en cada poste): 45° (inglete) en ambos extremos" + String.format(Locale.US, note, len(m, m.helRiseCm))});
            rows.add(new Object[]{1, d.chordLast + hv / 2.0, "Último tramo horizontal (último escalón): inicio a 45° (inglete), final a escuadra 90° sobre el poste del final" + String.format(Locale.US, note, len(m, d.chordLast))});
            int k = 1;
            for (Object[] r : rows) {
                ProjectModel.CutPiece p = new ProjectModel.CutPiece("Pasamanos", d.hand.profileName, (Integer) r[0],
                        (Double) r[1], (String) r[2], 0, 0, 0, 0);
                p.label = "PM" + k;
                p.number = k;
                k++;
                m.cutList.add(p);
            }
        }
        // Puertas de la escalera (marco, relleno, bisagras, chapa y su base).
        if (!d.doors.isEmpty()) m.cutList.addAll(StairDoor.rows(d.doors));
    }

    /** Altura (desde el piso) de lo mas alto de la escalera: poste central o pasamanos. */
    static double topHeight(ProjectModel m) {
        double pole = m.plateThickCm + m.helPoleLenCm;
        Data d = m.helRailData;
        if (d != null && d.railOn) {
            // Rolado: el pasamanos sigue subiendo hasta el poste del final.
            double extra = d.style == 0 ? m.helRiseCm * 2.0 * d.postBeta / Math.max(1e-6, d.turnRad) : 0.0;
            pole = Math.max(pole, d.steps * m.helRiseCm + d.heightCm + extra);
        }
        return pole;
    }
}
