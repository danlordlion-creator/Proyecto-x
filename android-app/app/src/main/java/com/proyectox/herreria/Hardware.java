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
        /**
         * true = hoja de la puerta del marco rectangular (como la puerta del cubo: bisagras en la orilla de la hoja,
         * chapa con su contra en el marco principal o en la otra hoja).
         */
        boolean leaf;
        /** De donde se mide la altura de la chapa (el piso): floorY, o abajo del marco principal en las hojas. */
        double floorRef;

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
        /** Ancho de la base (de la cara interna del marco hacia adentro) = lo que pide la chapa menos la cara del marco. */
        double plateW;
        /**
         * Contra de la chapa: solo en la puerta del cubo (la cara del cubo hace de marco que la recibe). Va sobre el
         * marco del cubo, a ras de su cara interna (la orilla del hueco), a la misma altura de la chapa.
         */
        boolean contraOn;
        double contraX0;
        double contraX1;
        double contraY0;
        double contraY1;
        double contraD;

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
        if (DoorLeaves.on(m)) return side <= 1; // hojas de la puerta: bisagras y chapa en los lados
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
        m.hwData2 = null;
        if (!enabled(m) || (m.hwHingeType <= 0 && m.hwLockType <= 0)) {
            m.hwData = null;
            return;
        }
        if (DoorLeaves.on(m)) {
            computeLeaves(m);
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
        d.floorRef = d.floorY;
        String fromBottom = d.cube ? " de la orilla de abajo de la puerta" : " del piso";
        StringBuilder info = new StringBuilder();

        // ---- Bisagras: repartidas parejo, a la misma distancia de las dos esquinas del lado ----
        if (m.hwHingeType > 0 && m.hwHingeType <= HINGES.length) {
            placeHinges(m, d, sideAllowed(m, m.hwHingeSide, false) ? m.hwHingeSide : 0, info, fromBottom);
        }

        // ---- Chapa: en un lado vertical, a la altura que se pida (al centro), con su base ----
        if (m.hwLockType > 0 && m.hwLockType <= LOCKS.length) {
            placeLock(m, d, sideAllowed(m, m.hwLockSide, true) ? m.hwLockSide : 1, info, fromBottom);
        }
        d.info = info.toString();
        m.hwData = d;
    }

    /** Bisagras repartidas parejo en el lado 'side', a la misma distancia de las dos esquinas. */
    private static void placeHinges(ProjectModel m, Data d, int side, StringBuilder info, String fromBottom) {
        {
            HingeType h = HINGES[m.hwHingeType - 1];
            d.hinge = h;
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
    }

    /** Chapa en el lado vertical 'side', a la altura que se pida (al centro), con su base y (si va) su contra. */
    private static void placeLock(ProjectModel m, Data d, int side, StringBuilder info, String fromBottom) {
        {
            LockType t = LOCKS[m.hwLockType - 1];
            d.lock = t;
            d.lockSide = side;
            double sg = side == 1 ? 1.0 : -1.0;
            double lo = d.floorY + t.baseH / 2.0 + 0.5;
            double hi = d.oy + d.hhOut - d.face - t.baseH / 2.0 - 0.5;
            double want = Math.max(0.0, m.hwLockHeightCm);
            // Puerta del cubo: si la altura pedida no cabe en la puerta, la chapa va al centro de la puerta.
            if (d.cube && want > 2.0 * d.hhOut) want = d.hhOut;
            double y = d.floorRef + want;
            if (hi > lo) y = Math.max(lo, Math.min(hi, y));
            else y = d.oy;
            d.lockY = y;
            // La chapa va al ras de la cara EXTERNA del marco (su orilla de afuera sobre la orilla del marco).
            d.lockX = d.ox + sg * (d.hwOut - t.bodyW / 2.0);
            // Base: se mide desde la cara INTERNA del marco hacia adentro. Lo que pide la chapa menos la cara del marco
            // (ej. chapa de 10 cm con marco de 5 cm = base de 5 cm): base + cara del marco = medida de la chapa, y
            // asi la chapa siempre queda a ras de la cara externa.
            double pw = t.baseW - d.face;
            d.plateW = Math.max(0.0, pw);
            d.plateOn = pw > 0.3;
            d.plateThick = Math.max(0.1, gaugeMm(d.leaf ? m.doorGauge : m.frameGauge, 3.0) / 10.0);
            if (d.plateOn) {
                d.plateX0 = d.ox + sg * (d.hwIn - pw);
                d.plateX1 = d.ox + sg * d.hwIn;
                d.plateY0 = y - t.baseH / 2.0;
                d.plateY1 = y + t.baseH / 2.0;
            }
            // Contra: solo en la puerta del cubo, sobre el marco del cubo a ras de su cara interna (orilla del hueco);
            // en las hojas de la puerta, sobre el marco principal o sobre la otra hoja.
            d.contraOn = d.cube || d.leaf;
            if (d.contraOn) {
                double cw;
                double ch;
                double cd;
                switch (t.kind) {
                    case LOCK_BAR: cw = 3.2; ch = t.bodyH * 0.9; cd = t.bodyD * 0.75; break;
                    case LOCK_BOX: cw = 3.6; ch = t.bodyH; cd = t.bodyD; break;
                    case LOCK_LATCH: cw = 2.5; ch = 2.8; cd = 1.6; break;
                    case LOCK_BOLT:
                    case LOCK_PADBOLT: cw = 3.4; ch = t.bodyH * 1.2; cd = 0.2; break;
                    default: cw = 2.5; ch = 7.0; cd = 0.15; break;
                }
                double inner = d.hwOut + CubeBox.GAP_CM;
                d.contraX0 = d.ox + sg * inner;
                d.contraX1 = d.ox + sg * (inner + cw);
                d.contraY0 = y - ch / 2.0;
                d.contraY1 = y + ch / 2.0;
                d.contraD = cd;
            }
            m.hardwareCost += Math.max(0.0, m.hwLockPrice);
            if (info.length() > 0) info.append("\n");
            info.append(String.format(Locale.US, "Chapa: %s en el lado %s, centro a %s%s, al ras de la cara externa del marco",
                    t.name, SIDE_NAMES[side], len(m, y - d.floorRef), fromBottom));
            if (d.plateOn) {
                info.append(String.format(Locale.US, " | %s: %s x %s, espesor %.1f mm, desde la cara interna del marco "
                                + "(%s de base + %s de cara del marco = %s)", t.baseName,
                        len(m, pw), len(m, t.baseH), d.plateThick * 10.0, len(m, pw), len(m, d.face), len(m, t.baseW)));
            } else {
                info.append(" | No necesita base: la cara del marco alcanza");
            }
            if (d.contraOn) {
                info.append(d.leaf ? (DoorLeaves.count(m) == 2 ? " | Contra en la otra hoja, a ras de su orilla"
                        : " | Contra en el marco principal, a ras de su cara interna")
                        : " | Contra en el marco del cubo, a ras de su cara interna");
            }
        }
    }

    /**
     * Marco rectangular con puertas: cada hoja lleva sus bisagras (una puerta: del lado que se elija; dos puertas: la
     * de la izquierda abre a la izquierda y la de la derecha a la derecha). La chapa va en la orilla que abre: con una
     * puerta, del lado contrario a las bisagras; con dos, en la orilla de en medio de la hoja que se elija.
     */
    private static void computeLeaves(ProjectModel m) {
        int n = DoorLeaves.count(m);
        StringBuilder info = new StringBuilder();
        Data[] out = new Data[n];
        int lockLeaf = n == 2 ? (m.hwLockSide == 0 ? 0 : 1) : 0;
        for (int j = 0; j < n; j++) {
            double[] r = DoorLeaves.leafRect(m, j);
            Data d = new Data();
            d.leaf = true;
            d.face = DoorLeaves.faceCm(m);
            d.depth = DoorLeaves.depthCm(m);
            d.hwOut = r[2] / 2.0;
            d.hhOut = r[3] / 2.0;
            d.hwIn = d.hwOut - d.face;
            d.hhIn = d.hhOut - d.face;
            d.ox = r[0];
            d.oy = r[1];
            d.floorY = r[1] - d.hhOut;
            // La altura de la chapa se mide del piso (abajo del marco principal).
            d.floorRef = -(m.innerHeightCm / 2.0 + m.frameFaceCm);
            d.zFront = d.depth / 2.0;
            String tag = n == 2 ? (j == 0 ? "Hoja izquierda: " : "Hoja derecha: ") : "Puerta: ";
            StringBuilder li = new StringBuilder();
            if (m.hwHingeType > 0 && m.hwHingeType <= HINGES.length) {
                int hs = n == 2 ? j : (m.hwHingeSide == 1 ? 1 : 0);
                placeHinges(m, d, hs, li, " de la orilla de abajo de la hoja");
            }
            if (m.hwLockType > 0 && m.hwLockType <= LOCKS.length && j == lockLeaf) {
                int ls = n == 2 ? (j == 0 ? 1 : 0) : (m.hwHingeSide == 1 ? 0 : 1);
                placeLock(m, d, ls, li, " del piso");
            }
            d.info = li.toString();
            if (li.length() > 0) {
                if (info.length() > 0) info.append("\n");
                info.append(tag).append(li);
            }
            out[j] = d;
        }
        if (n > 0) out[0].info = info.toString();
        m.hwData = n > 0 ? out[0] : null;
        m.hwData2 = n > 1 ? out[1] : null;
    }

    /** Renglones de la lista: bisagras, chapa y su base (se agregan al final, con la numeracion ya hecha). */
    static void addCutRows(ProjectModel m) {
        Data d = m.hwData;
        if (d == null) return;
        Data d2 = m.hwData2;
        if (d.hinge != null) {
            StringBuilder pos = new StringBuilder();
            for (int i = 0; i < d.hingeCenters.length; i++) {
                if (i > 0) pos.append(", ");
                pos.append(len(m, d.hingeCenters[i] - d.sideStart(d.hingeSide)));
            }
            String where = d.leaf ? (d2 != null ? "Lado izquierdo de la hoja izquierda y lado derecho de la hoja derecha"
                    : "Lado " + SIDE_NAMES[d.hingeSide] + " de la puerta") : "Lado " + SIDE_NAMES[d.hingeSide];
            String desc = String.format(Locale.US, "%s | Pieza comprada | %s, %s | A %s de las esquinas | Centros a %s %s",
                    d.hinge.name, where,
                    d.cube || d.leaf ? "en la orilla de la puerta (holgura de 1/8\")" : "por fuera del marco",
                    len(m, d.hingeMargin), pos,
                    d.hingeSide <= 1 ? (d.cube || d.leaf ? "de la orilla de abajo de la puerta" : "del piso") : "de la esquina izquierda");
            int qty = d.hingeCount + (d2 != null && d2.hinge != null ? d2.hingeCount : 0);
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Aditam.", d.hinge.barrel ? "Bisagra tubular" : "Bisagra de libro",
                    qty, d.hinge.len, desc, 0, 0, 0, 0);
            p.label = "AB1";
            p.number = 1;
            m.cutList.add(p);
        }
        Data dl = d.lock != null ? d : (d2 != null && d2.lock != null ? d2 : null);
        if (dl != null) {
            String ref = dl.cube ? "de la orilla de abajo de la puerta" : "del piso";
            String contra = !dl.contraOn ? "" : dl.leaf
                    ? (d2 != null ? " | Con su contra en la otra hoja" : " | Con su contra en el marco principal")
                    : " | Con su contra en el marco del cubo";
            String leafTxt = dl.leaf && d2 != null ? (dl == d ? " (hoja izquierda, orilla de en medio)" : " (hoja derecha, orilla de en medio)") : "";
            String desc = String.format(Locale.US, "%s | Pieza comprada | Lado %s%s, centro a %s %s | Al ras de la cara externa del marco%s",
                    dl.lock.name, SIDE_NAMES[dl.lockSide], leafTxt, len(m, dl.lockY - dl.floorRef), ref, contra);
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Aditam.", "Chapa", 1, dl.lock.bodyW, desc, 0, 0, 0, 0);
            p.label = "AC1";
            p.number = 1;
            m.cutList.add(p);
            if (dl.plateOn) {
                double pw = Math.abs(dl.plateX1 - dl.plateX0);
                String pd = String.format(Locale.US,
                        "%s: %s x %s, espesor %.1f mm (el del material del marco) | Desde la cara interna del lado %s hacia adentro, centrada a %s %s | %s de base + %s de cara del marco = %s: la chapa queda a ras de la cara externa",
                        dl.lock.baseName, len(m, pw), len(m, dl.lock.baseH), dl.plateThick * 10.0, SIDE_NAMES[dl.lockSide],
                        len(m, dl.lockY - dl.floorRef), ref, len(m, pw), len(m, dl.face), len(m, dl.lock.baseW));
                ProjectModel.CutPiece b = new ProjectModel.CutPiece("Base", dl.lock.baseName, 1, dl.lock.baseH, pd, 0, 0, 0, 0);
                b.label = "BC1";
                b.number = 1;
                m.cutList.add(b);
            }
        }
    }
    // ------------------------------------------------------------------
    // Piezas del interior contra la base de la chapa
    // ------------------------------------------------------------------

    /** Rectangulo de la base de la chapa {minX, minY, maxX, maxY}; null si no hay base. */
    static double[] plateRect(Data d) {
        if (d == null || d.lock == null || !d.plateOn) return null;
        return new double[]{Math.min(d.plateX0, d.plateX1), Math.min(d.plateY0, d.plateY1),
                Math.max(d.plateX0, d.plateX1), Math.max(d.plateY0, d.plateY1)};
    }

    /**
     * Pieza del interior (eje de (x1, y1) a (x2, y2), media cara 'half') que pasaria por detras de la base de la chapa:
     * devuelve los tramos que quedan, cada uno con una punta topando con la cara de la base ({x1, y1, x2, y2}; los
     * verticales quedan en dos partes, arriba y abajo de la base; los horizontales llegan hasta la cara de la base).
     * null = la pieza no toca la base.
     */
    static java.util.List<double[]> cutByPlate(double x1, double y1, double x2, double y2, double half, double[] r) {
        if (r == null) return null;
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return null;
        double nx = -dy / len * half;
        double ny = dx / len * half;
        // Rectangulo un poquito mas chico: una pieza que solo roza la orilla no se parte.
        double e = 0.05;
        double[][] corners = {{r[0] + e, r[1] + e}, {r[2] - e, r[1] + e}, {r[2] - e, r[3] - e}, {r[0] + e, r[3] - e}};
        java.util.List<double[]> pts = new java.util.ArrayList<>();
        for (double[] c : corners) {
            pts.add(new double[]{c[0] + nx, c[1] + ny});
            pts.add(new double[]{c[0] - nx, c[1] - ny});
        }
        double[][] hull = convexHull(pts);
        if (hull.length < 3) return null;
        // Recorte del eje contra el poligono convexo (base agrandada por la media cara de la pieza).
        double t0 = 0.0;
        double t1 = 1.0;
        int n = hull.length;
        for (int i = 0; i < n; i++) {
            double[] a = hull[i];
            double[] b = hull[(i + 1) % n];
            // Normal hacia afuera (el casco va en sentido antihorario).
            double ex = b[0] - a[0];
            double ey = b[1] - a[1];
            double onx = ey;
            double ony = -ex;
            double num = onx * (x1 - a[0]) + ony * (y1 - a[1]);
            double den = onx * dx + ony * dy;
            if (Math.abs(den) < 1e-12) {
                if (num > 0) return null;
                continue;
            }
            double t = -num / den;
            if (den < 0) t0 = Math.max(t0, t);
            else t1 = Math.min(t1, t);
            if (t0 > t1) return null;
        }
        if ((t1 - t0) * len < 0.05) return null;
        java.util.List<double[]> out = new java.util.ArrayList<>();
        if (t0 * len >= 1.0) out.add(new double[]{x1, y1, x1 + dx * t0, y1 + dy * t0});
        if ((1.0 - t1) * len >= 1.0) out.add(new double[]{x1 + dx * t1, y1 + dy * t1, x2, y2});
        return out;
    }

    /** Casco convexo (sentido antihorario). */
    private static double[][] convexHull(java.util.List<double[]> in) {
        java.util.List<double[]> p = new java.util.ArrayList<>(in);
        java.util.Collections.sort(p, (a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : Double.compare(a[1], b[1]));
        int n = p.size();
        if (n < 3) return p.toArray(new double[0][]);
        double[][] h = new double[2 * n][];
        int k = 0;
        for (int i = 0; i < n; i++) {
            while (k >= 2 && crossH(h[k - 2], h[k - 1], p.get(i)) <= 0) k--;
            h[k++] = p.get(i);
        }
        for (int i = n - 2, lo = k + 1; i >= 0; i--) {
            while (k >= lo && crossH(h[k - 2], h[k - 1], p.get(i)) <= 0) k--;
            h[k++] = p.get(i);
        }
        return java.util.Arrays.copyOf(h, Math.max(0, k - 1));
    }

    private static double crossH(double[] o, double[] a, double[] b) {
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
    }

    /** Texto que se agrega a la pieza partida por la base de la chapa. */
    static final String PLATE_CUT_NOTE = "La punta que topa con la base de la chapa va recta 90° (0° tronz.)";

    /**
     * Marco cuadrado / rectangular y de 3 lados: las piezas del interior que pasarian por detras de la base de la
     * chapa se parten (verticales: arriba y abajo de la base) o se acortan (horizontales: hasta la cara de la base),
     * en el dibujo y en la lista. Se llama antes de calcular tramos y numeracion.
     */
    static void clipInfill(ProjectModel m) {
        Data d = m.hwData;
        if (d == null || d.cube || d.leaf) return;
        clipInfillRect(m, plateRect(d));
    }

    /** Parte o acorta las piezas del interior (m.innerSegments) que pasarian por detras de la base r de la chapa. */
    static void clipInfillRect(ProjectModel m, double[] r) {
        if (r == null) return;
        java.util.List<ProjectModel.CutPiece> segs = m.innerSegments;
        int lineSeed = 700000;
        for (int i = segs.size() - 1; i >= 0; i--) {
            ProjectModel.CutPiece p = segs.get(i);
            if (!"Interior".equals(p.group) || p.anchorPost || p.solera) continue;
            double half = Math.max(0.25, m.faceOf(p) / 2.0);
            java.util.List<double[]> rest = cutByPlate(p.x1, p.y1, p.x2, p.y2, half, r);
            if (rest == null) continue;
            // Renglon de la lista que corresponde a esta pieza (mismo largo y material).
            ProjectModel.CutPiece row = null;
            for (ProjectModel.CutPiece cr : m.cutList) {
                if ("Interior".equals(cr.group) && !cr.anchorPost && cr.alt == p.alt && cr.quantity > 0
                        && Math.abs(cr.lengthCm - p.lengthCm) < 0.06
                        && (cr.spec == null ? "" : cr.spec.key()).equals(p.spec == null ? "" : p.spec.key())) {
                    row = cr;
                    break;
                }
            }
            if (row == null) continue; // sin su renglon no se toca (la lista y el dibujo deben cuadrar)
            double cl = Math.hypot(p.x2 - p.x1, p.y2 - p.y1);
            double tipEach = Math.max(0.0, p.lengthCm - cl) / 2.0;
            row.quantity--;
            if (row.quantity <= 0) m.cutList.remove(row);
            segs.remove(i);
            int line = p.lineId >= 0 ? p.lineId : lineSeed + i;
            for (double[] q : rest) {
                double ql = Math.hypot(q[2] - q[0], q[3] - q[1]) + tipEach;
                ProjectModel.CutPiece np = copyPiece(p, ql, q);
                np.lineId = line;
                segs.add(i, np);
                ProjectModel.CutPiece nr = copyPiece(row, ql, q);
                nr.quantity = 1;
                nr.x1 = q[0];
                nr.y1 = q[1];
                nr.x2 = q[2];
                nr.y2 = q[3];
                m.cutList.add(nr);
            }
        }
    }

    private static ProjectModel.CutPiece copyPiece(ProjectModel.CutPiece p, double len, double[] q) {
        String desc = p.cutAngles == null || p.cutAngles.isEmpty() ? PLATE_CUT_NOTE
                : (p.cutAngles.contains(PLATE_CUT_NOTE) ? p.cutAngles : p.cutAngles + " | " + PLATE_CUT_NOTE);
        ProjectModel.CutPiece c = new ProjectModel.CutPiece(p.group, p.profileName, p.quantity, len, desc,
                q[0], q[1], q[2], q[3]);
        c.alt = p.alt;
        c.spec = p.spec;
        c.solera = p.solera;
        c.shortPost = p.shortPost;
        c.sourceStrokeIndex = p.sourceStrokeIndex;
        c.generatedMemberIndex = p.generatedMemberIndex;
        c.widthCm = p.widthCm;
        c.depthCm = p.depthCm;
        c.lineId = p.lineId;
        return c;
    }
}
