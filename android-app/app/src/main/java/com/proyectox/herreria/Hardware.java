package com.proyectox.herreria;

import java.util.Locale;

/**
 * Artefactos / aditamentos: bisagras y cerraduras (chapas) sobre marcos cuadrados / rectangulares y de 3 lados, y
 * en la puerta del cubo / cajon (ahi el "marco" es la puerta: centro en (ox, oy), frente en z = zFront).
 * Java puro (sin Android): catalogo con medidas, acomodo en el lado del marco, base para la chapa, renglones de la lista
 * y costo. La vista 3D solo dibuja lo que aqui se calcula.
 *
 * Coordenadas del marco: centro en (0, 0), x a la derecha, y hacia arriba; el frente del marco es z = +fondo/2.
 * Lados: 0 = izquierdo, 1 = derecho, 2 = de arriba, 3 = de abajo (solo en el marco de 4 lados).
 *
 * Medidas tomadas de fichas tecnicas de Truper / Hermex (bisagras tubulares soldables: 3/8" de 45 mm, 1/2" de 55 mm,
 * 5/8" de 16 x 65 mm, 1" de 95 mm; la de 3/4" es aproximada). Las chapas son medidas aproximadas de piezas comunes.
 */
final class Hardware {

    private Hardware() {
    }

    static final String[] SIDE_NAMES = {"izquierdo", "derecho", "de arriba", "de abajo"};

    /** Bisagra: de libro (dos hojas y nudillo) o tubular de barril (para soldar). Medidas en cm. */
    static final class HingeType {
        final String name;
        final boolean barrel;
        /** Largo a lo largo del eje. */
        final double len;
        /** De libro: ancho abierta (las dos hojas). Tubular: diametro. */
        final double width;
        /** De libro: espesor de la hoja. */
        final double thick;

        HingeType(String name, boolean barrel, double len, double width, double thick) {
            this.name = name;
            this.barrel = barrel;
            this.len = len;
            this.width = width;
            this.thick = thick;
        }
    }

    static final HingeType[] HINGES = {
            new HingeType("Bisagra de libro 3\" (75 x 75 mm, 2 mm)", false, 7.5, 7.5, 0.20),
            new HingeType("Bisagra de libro 3-1/2\" (89 x 89 mm, 2.5 mm)", false, 8.9, 8.9, 0.25),
            new HingeType("Bisagra de libro 4\" (100 x 100 mm, 3 mm)", false, 10.0, 10.0, 0.30),
            new HingeType("Bisagra tubular (barril) 3/8\" (Ø 9.5 x 45 mm)", true, 4.5, 0.95, 0.0),
            new HingeType("Bisagra tubular (barril) 1/2\" (Ø 12.7 x 55 mm)", true, 5.5, 1.27, 0.0),
            new HingeType("Bisagra tubular (barril) 5/8\" (Ø 16 x 65 mm)", true, 6.5, 1.6, 0.0),
            new HingeType("Bisagra tubular (barril) 3/4\" (Ø 19 x 75 mm aprox.)", true, 7.5, 1.9, 0.0),
            new HingeType("Bisagra tubular (barril) 1\" (Ø 25.4 x 95 mm)", true, 9.5, 2.54, 0.0),
    };

    /** Tipos de chapa (como se dibujan). */
    static final int LOCK_BAR = 0;
    static final int LOCK_BOX = 1;
    static final int LOCK_KNOB = 2;
    static final int LOCK_LEVER = 3;
    /** Picaporte de palanca (de carrito / caja): tira con pasador cuadrado y palanca con argolla. */
    static final int LOCK_LATCH = 4;
    /** Pasador de barra redonda sobre placa, con su contra (pieza de espera). */
    static final int LOCK_BOLT = 5;
    /** Pasador con portacandado: placa, barra y contra con oreja para candado. */
    static final int LOCK_PADBOLT = 6;

    /** Cerradura / chapa: medidas del cuerpo y de la base que necesita (cm). */
    static final class LockType {
        final String name;
        final String baseName;
        final int kind;
        /** Base que necesita: hacia adentro del marco (desde la orilla de afuera) x a lo largo del lado. */
        final double baseW;
        final double baseH;
        /** Cuerpo: ancho, alto y fondo (para barra / caja). Perilla y palanca usan sus propias medidas. */
        final double bodyW;
        final double bodyH;
        final double bodyD;
        /** true = cromada; false = negra / gris. */
        final boolean chrome;

        LockType(String name, String baseName, int kind, double baseW, double baseH,
                 double bodyW, double bodyH, double bodyD, boolean chrome) {
            this.name = name;
            this.baseName = baseName;
            this.kind = kind;
            this.baseW = baseW;
            this.baseH = baseH;
            this.bodyW = bodyW;
            this.bodyH = bodyH;
            this.bodyD = bodyD;
            this.chrome = chrome;
        }
    }

    static final LockType[] LOCKS = {
            new LockType("Chapa de barra para taller, negra (cuerpo 10 x 8 cm)", "Base para chapa de barra", LOCK_BAR,
                    14.0, 11.0, 10.0, 8.0, 4.0, false),
            new LockType("Chapa de barra cromada (cuerpo 10 x 8 cm)", "Base para chapa de barra", LOCK_BAR,
                    14.0, 11.0, 10.0, 8.0, 4.0, true),
            new LockType("Chapa de sobreponer con contra (12 x 9 cm)", "Base para chapa de sobreponer", LOCK_BOX,
                    15.0, 11.0, 12.0, 9.0, 3.5, false),
            new LockType("Cerradura de perilla (bola) doméstica, roseta Ø 6.5 cm", "Base para perilla", LOCK_KNOB,
                    10.0, 10.0, 6.5, 6.5, 0.0, true),
            new LockType("Picaporte / manija de palanca, roseta Ø 6.5 cm", "Base para picaporte", LOCK_LEVER,
                    10.0, 12.0, 6.5, 6.5, 0.0, true),
            new LockType("Picaporte galvanizado de palanca con argolla (de carrito, 20 cm)", "Base para picaporte de palanca",
                    LOCK_LATCH, 22.0, 5.0, 20.0, 2.6, 2.0, false),
            new LockType("Pasador de barra inoxidable con contra (placa 10 x 6 cm)", "Base para pasador", LOCK_BOLT,
                    12.0, 8.0, 10.0, 6.0, 1.6, true),
            new LockType("Pasador galvanizado con portacandado (placa 8 x 4 cm)", "Base para pasador", LOCK_PADBOLT,
                    10.0, 6.0, 8.0, 4.0, 1.4, false),
    };

    /** Resultado: medidas del marco y acomodo de bisagras y chapa. */
    static final class Data {
        double hwIn;
        double hhIn;
        double hwOut;
        double hhOut;
        double face;
        double depth;
        /** Altura del piso (abajo del marco o, en la puerta de 3 lados, abajo de los lados). */
        double floorY;
        boolean door;
        /** Centro del marco (en el cubo: centro de la puerta) y cara del frente (z). */
        double ox;
        double oy;
        double zFront;
        /** true = puerta del cubo (solo bisagras). */
        boolean cube;

        HingeType hinge;
        int hingeSide;
        int hingeCount;
        double hingeMargin;
        /** Centro de cada bisagra, medido a lo largo del lado (y en los lados, x arriba/abajo). */
        double[] hingeCenters = new double[0];

        LockType lock;
        int lockSide;
        double lockX;
        double lockY;
        boolean plateOn;
        double plateX0;
        double plateX1;
        double plateY0;
        double plateY1;
        double plateThick;

        String info = "";

        /** Principio y fin del lado s (a lo largo). */
        double sideStart(int s) {
            return (s <= 1) ? floorY : ox - hwOut;
        }

        double sideEnd(int s) {
            return (s <= 1) ? oy + hhOut : ox + hwOut;
        }

        /** Punto del marco: s = a lo largo del lado, o = hacia afuera desde la orilla. {x, y}. */
        double[] toWorld(int side, double s, double o) {
            switch (side) {
                case 0: return new double[]{ox - hwOut - o, s};
                case 1: return new double[]{ox + hwOut + o, s};
                case 2: return new double[]{s, oy + hhOut + o};
                default: return new double[]{s, oy - hhOut - o};
            }
        }
    }

    /** La seccion solo existe en marcos cuadrados / rectangulares y de 3 lados. */
    static boolean enabled(ProjectModel m) {
        return m.shape == ProjectModel.ShapeType.RECTANGLE || m.shape == ProjectModel.ShapeType.DOOR3
                || m.shape.isCube();
    }

    /** Lados donde se puede poner: bisagra en cualquiera (abajo solo con 4 lados); chapa solo en los lados verticales. */
    static boolean sideAllowed(ProjectModel m, int side, boolean lock) {
        if (side < 0 || side > 3) return false;
        if (m.shape.isCube()) return !lock || side <= 1; // puerta del cubo: bisagras en cualquier lado, chapa a los lados
        if (lock) return side <= 1;
        return side != 3 || m.shape == ProjectModel.ShapeType.RECTANGLE;
    }

    /** Lado permitido mas cercano al punto (x, y) del marco. */
    static int nearestSide(ProjectModel m, double x, double y, boolean lock) {
        Data d = m.hwData;
        if (d == null) return lock ? 1 : 0;
        int best = lock ? 1 : 0;
        double bd = Double.MAX_VALUE;
        for (int s = 0; s < 4; s++) {
            if (!sideAllowed(m, s, lock)) continue;
            double[] a = d.toWorld(s, d.sideStart(s), 0.0);
            double[] b = d.toWorld(s, d.sideEnd(s), 0.0);
            double dist = distSeg(x, y, a[0], a[1], b[0], b[1]);
            if (dist < bd) {
                bd = dist;
                best = s;
            }
        }
        return best;
    }

    private static double distSeg(double px, double py, double ax, double ay, double bx, double by) {
        double vx = bx - ax;
        double vy = by - ay;
        double l2 = vx * vx + vy * vy;
        double t = l2 > 1e-9 ? ((px - ax) * vx + (py - ay) * vy) / l2 : 0.0;
        t = Math.max(0.0, Math.min(1.0, t));
        return Math.hypot(px - (ax + t * vx), py - (ay + t * vy));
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

    private static String len(ProjectModel m, double cm) {
        return LocalizationHelper.formatShortLength(cm, m.unitSystem);
    }

    /** Calcula el acomodo; se llama con el marco ya armado (medidas interiores y del perfil listas). */
    static void compute(ProjectModel m) {
        m.hardwareCost = 0.0;
        if (!enabled(m) || (m.hwHingeType <= 0 && m.hwLockType <= 0)) {
            m.hwData = null;
            return;
        }
        Data d = new Data();
        d.door = m.shape == ProjectModel.ShapeType.DOOR3;
        d.cube = m.shape.isCube();
        d.face = Math.max(0.3, m.frameFaceCm);
        d.depth = Math.max(0.3, m.frameDepthCm);
        if (d.cube) {
            // Puerta del cubo: las bisagras van en la orilla de la puerta (en la holgura de 1/8").
            CubeBox.Data c = m.cubeData;
            if (c == null) {
                m.hwData = null;
                return;
            }
            d.hwOut = c.doorW / 2.0;
            d.hhOut = c.doorH / 2.0;
            d.hwIn = d.hwOut - d.face;
            d.hhIn = d.hhOut - d.face;
            d.ox = 0.0;
            d.oy = c.doorCy;
            d.floorY = c.doorCy - d.hhOut;
            d.zFront = c.D / 2.0;
        } else {
            d.hwIn = m.innerWidthCm / 2.0;
            d.hhIn = m.innerHeightCm / 2.0;
            d.hwOut = d.hwIn + d.face;
            d.hhOut = d.hhIn + d.face;
            d.floorY = d.door ? -d.hhIn : -d.hhOut;
            d.zFront = d.depth / 2.0;
        }
        String fromBottom = d.cube ? " de la orilla de abajo de la puerta" : " del piso";
        StringBuilder info = new StringBuilder();

        // ---- Bisagras: repartidas parejo, a la misma distancia de las dos esquinas del lado ----
        if (m.hwHingeType > 0 && m.hwHingeType <= HINGES.length) {
            HingeType h = HINGES[m.hwHingeType - 1];
            d.hinge = h;
            int side = sideAllowed(m, m.hwHingeSide, false) ? m.hwHingeSide : 0;
            d.hingeSide = side;
            double s0 = d.sideStart(side);
            double s1 = d.sideEnd(side);
            double sideLen = s1 - s0;
            int k = Math.max(1, Math.min(6, m.hwHingeCount));
            while (k > 1 && k * h.len > sideLen - 2.0) k--;
            d.hingeCount = k;
            double mg = Math.max(0.0, m.hwHingeMarginCm);
            mg = Math.min(mg, Math.max(0.0, (sideLen - k * h.len) / 2.0));
            d.hingeMargin = mg;
            d.hingeCenters = new double[k];
            if (k == 1) {
                d.hingeCenters[0] = (s0 + s1) / 2.0;
            } else {
                double c0 = s0 + mg + h.len / 2.0;
                double c1 = s1 - mg - h.len / 2.0;
                for (int i = 0; i < k; i++) d.hingeCenters[i] = c0 + (c1 - c0) * i / (k - 1);
            }
            m.hardwareCost += k * Math.max(0.0, m.hwHingePrice);
            info.append(String.format(Locale.US, "Bisagras: %d × %s en el lado %s", k, h.name, SIDE_NAMES[side]));
            if (k > 1) {
                double gap = (d.hingeCenters[1] - d.hingeCenters[0]) - h.len;
                info.append(String.format(Locale.US, " | a %s de las esquinas | %s libres entre bisagras", len(m, mg), len(m, gap)));
            }
            info.append(" | centros a ");
            for (int i = 0; i < k; i++) {
                if (i > 0) info.append(", ");
                info.append(len(m, d.hingeCenters[i] - s0));
            }
            info.append(side <= 1 ? fromBottom : " de la esquina izquierda");
        }

        // ---- Chapa: en un lado vertical, a la altura que se pida (al centro), con su base ----
        if (m.hwLockType > 0 && m.hwLockType <= LOCKS.length) {
            LockType t = LOCKS[m.hwLockType - 1];
            d.lock = t;
            int side = sideAllowed(m, m.hwLockSide, true) ? m.hwLockSide : 1;
            d.lockSide = side;
            double sg = side == 1 ? 1.0 : -1.0;
            double lo = d.floorY + t.baseH / 2.0 + 0.5;
            double hi = d.oy + d.hhOut - d.face - t.baseH / 2.0 - 0.5;
            double want = Math.max(0.0, m.hwLockHeightCm);
            // Puerta del cubo: si la altura pedida no cabe en la puerta, la chapa va al centro de la puerta.
            if (d.cube && want > 2.0 * d.hhOut) want = d.hhOut;
            double y = d.floorY + want;
            if (hi > lo) y = Math.max(lo, Math.min(hi, y));
            else y = d.oy;
            d.lockY = y;
            // La chapa va al ras de la cara de afuera del marco.
            d.lockX = d.ox + sg * (d.hwOut - t.bodyW / 2.0);
            // Base: lo que necesita la chapa menos lo que ya da la cara del marco, mas 1 cm montado sobre el marco
            // para soldarla (ej. base de 10 cm con marco de 3 cm = placa de 8 cm).
            // La base sale desde la cara de adentro del marco: base + cara del marco = lo que pide la chapa.
            double inner = d.hwOut - t.baseW;          // hasta donde llega la base (hacia adentro)
            double onFrame = d.hwIn;                    // donde empieza: la cara de adentro del marco
            double pw = onFrame - inner;
            d.plateOn = pw > 0.5;
            d.plateThick = Math.max(0.1, gaugeMm(m.frameGauge, 3.0) / 10.0);
            if (d.plateOn) {
                d.plateX0 = d.ox + sg * inner;
                d.plateX1 = d.ox + sg * onFrame;
                d.plateY0 = y - t.baseH / 2.0;
                d.plateY1 = y + t.baseH / 2.0;
            }
            m.hardwareCost += Math.max(0.0, m.hwLockPrice);
            if (info.length() > 0) info.append("\n");
            info.append(String.format(Locale.US, "Chapa: %s en el lado %s, centro a %s%s", t.name,
                    SIDE_NAMES[side], len(m, y - d.floorY), fromBottom));
            if (d.plateOn) {
                info.append(String.format(Locale.US, " | %s: %s x %s, espesor %.1f mm", t.baseName,
                        len(m, pw), len(m, t.baseH), d.plateThick * 10.0));
            } else {
                info.append(" | No necesita base: la cara del marco alcanza");
            }
        }
        d.info = info.toString();
        m.hwData = d;
    }

    /** Renglones de la lista: bisagras, chapa y su base (se agregan al final, con la numeracion ya hecha). */
    /**
     * La base de la chapa es solida: los barrotes que pasan por ella se parten en dos y cada tramo topa con su cara
     * (los verticales arriba y abajo de la base; los horizontales terminan contra su orilla). Corrige tambien los
     * renglones de la lista que se usan para la compra.
     */
    static void clipInfillAtPlate(ProjectModel m) {
        Data d = m.hwData;
        if (d == null || d.lock == null || !d.plateOn) return;
        double rx0 = Math.min(d.plateX0, d.plateX1);
        double rx1 = Math.max(d.plateX0, d.plateX1);
        double ry0 = Math.min(d.plateY0, d.plateY1);
        double ry1 = Math.max(d.plateY0, d.plateY1);
        java.util.List<ProjectModel.CutPiece> out = new java.util.ArrayList<>();
        for (ProjectModel.CutPiece s : m.innerSegments) {
            double dx = s.x2 - s.x1;
            double dy = s.y2 - s.y1;
            double lc = Math.hypot(dx, dy);
            if (lc < 0.1) {
                out.add(s);
                continue;
            }
            double ux = dx / lc;
            double uy = dy / lc;
            // El barrote toca la base si su ancho la alcanza (se ensancha la base solo de lado a lado del barrote).
            double hf = Math.max(0.1, m.faceOf(s)) / 2.0;
            double ex = hf * Math.abs(uy);
            double ey = hf * Math.abs(ux);
            double[] tt = clipParams(s.x1, s.y1, dx, dy, rx0 - ex, rx1 + ex, ry0 - ey, ry1 + ey);
            if (tt == null || tt[1] - tt[0] < 1e-6) {
                out.add(s);
                continue;
            }
            // Tramos que quedan fuera de la base: [0, t0] y [t1, 1].
            double extra = Math.max(0.0, s.lengthCm - lc) / 2.0; // puntas de corte en angulo (contra el marco)
            removeOneRow(m, s);
            for (int k = 0; k < 2; k++) {
                double a = k == 0 ? 0.0 : tt[1];
                double b = k == 0 ? tt[0] : 1.0;
                if ((b - a) * lc < 0.5) continue;
                ProjectModel.CutPiece p = new ProjectModel.CutPiece(s.group, s.profileName, 1,
                        (b - a) * lc + extra, s.cutAngles + " | Topa con la base de la chapa",
                        s.x1 + dx * a, s.y1 + dy * a, s.x1 + dx * b, s.y1 + dy * b);
                p.alt = s.alt;
                p.spec = s.spec;
                p.solera = s.solera;
                p.widthCm = s.widthCm;
                p.sourceStrokeIndex = s.sourceStrokeIndex;
                p.generatedMemberIndex = s.generatedMemberIndex;
                out.add(p);
                ProjectModel.CutPiece r = new ProjectModel.CutPiece("Interior", s.profileName, 1, p.lengthCm,
                        p.cutAngles, 0, 0, 0, 0);
                r.alt = s.alt;
                r.spec = s.spec;
                r.solera = s.solera;
                m.cutList.add(r);
            }
        }
        m.innerSegments.clear();
        m.innerSegments.addAll(out);
    }

    /** Parte de la recta p + t*(dx, dy), t en [0, 1], dentro del rectangulo; null si no lo toca. */
    private static double[] clipParams(double px, double py, double dx, double dy, double x0, double x1, double y0,
                                       double y1) {
        double t0 = 0.0;
        double t1 = 1.0;
        double[] pp = {-dx, dx, -dy, dy};
        double[] qq = {px - x0, x1 - px, py - y0, y1 - py};
        for (int i = 0; i < 4; i++) {
            if (Math.abs(pp[i]) < 1e-12) {
                if (qq[i] < 0) return null;
                continue;
            }
            double r = qq[i] / pp[i];
            if (pp[i] < 0) {
                if (r > t1) return null;
                if (r > t0) t0 = r;
            } else {
                if (r < t0) return null;
                if (r < t1) t1 = r;
            }
        }
        return new double[]{t0, t1};
    }

    /** Quita una pieza de la lista de compra (renglon con el mismo largo y material). */
    private static void removeOneRow(ProjectModel m, ProjectModel.CutPiece s) {
        for (int i = 0; i < m.cutList.size(); i++) {
            ProjectModel.CutPiece r = m.cutList.get(i);
            if (!"Interior".equals(r.group) || r.anchorPost || r.alt != s.alt || r.quantity <= 0) continue;
            if (Math.abs(r.lengthCm - s.lengthCm) > 0.06) continue;
            if (r.quantity == 1) m.cutList.remove(i);
            else r.quantity--;
            return;
        }
    }

    static void addCutRows(ProjectModel m) {
        Data d = m.hwData;
        if (d == null) return;
        if (d.hinge != null) {
            StringBuilder pos = new StringBuilder();
            for (int i = 0; i < d.hingeCenters.length; i++) {
                if (i > 0) pos.append(", ");
                pos.append(len(m, d.hingeCenters[i] - d.sideStart(d.hingeSide)));
            }
            String desc = String.format(Locale.US, "%s | Pieza comprada | Lado %s, %s | A %s de las esquinas | Centros a %s %s",
                    d.hinge.name, SIDE_NAMES[d.hingeSide],
                    d.cube ? "en la orilla de la puerta (holgura de 1/8\")" : "por fuera del marco",
                    len(m, d.hingeMargin), pos,
                    d.hingeSide <= 1 ? (d.cube ? "de la orilla de abajo de la puerta" : "del piso") : "de la esquina izquierda");
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Aditam.", d.hinge.barrel ? "Bisagra tubular" : "Bisagra de libro",
                    d.hingeCount, d.hinge.len, desc, 0, 0, 0, 0);
            p.label = "AB1";
            p.number = 1;
            m.cutList.add(p);
        }
        if (d.lock != null) {
            String ref = d.cube ? "de la orilla de abajo de la puerta" : "del piso";
            String desc = String.format(Locale.US, "%s | Pieza comprada | Lado %s, centro a %s %s",
                    d.lock.name, SIDE_NAMES[d.lockSide], len(m, d.lockY - d.floorY), ref);
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Aditam.", "Chapa", 1, d.lock.bodyW, desc, 0, 0, 0, 0);
            p.label = "AC1";
            p.number = 1;
            m.cutList.add(p);
            if (d.plateOn) {
                double pw = Math.abs(d.plateX1 - d.plateX0);
                String pd = String.format(Locale.US,
                        "%s: %s x %s, espesor %.1f mm (el del material del marco) | Por dentro del lado %s, centrada a %s %s, desde la cara de adentro del marco (base + cara del marco = lo que pide la chapa)",
                        d.lock.baseName, len(m, pw), len(m, d.lock.baseH), d.plateThick * 10.0, SIDE_NAMES[d.lockSide],
                        len(m, d.lockY - d.floorY), ref);
                ProjectModel.CutPiece b = new ProjectModel.CutPiece("Base", d.lock.baseName, 1, d.lock.baseH, pd, 0, 0, 0, 0);
                b.label = "BC1";
                b.number = 1;
                m.cutList.add(b);
            }
        }
    }
}
