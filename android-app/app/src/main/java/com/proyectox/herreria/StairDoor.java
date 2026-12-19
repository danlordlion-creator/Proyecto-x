package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Puertas de las escaleras (recta y helicoidal): una al inicio (al frente del primer escalon) y/o una arriba (al
 * final del ultimo escalon). Java puro (sin Android).
 *
 * La puerta es un marco (del material de la puerta, ProjectModel.doorSpec) con postes de relleno verticales por
 * dentro, sus bisagras en una orilla y su chapa / picaporte en la otra. Va por dentro de los pasamanos con 1/8" de luz
 * a los lados (contra los postes, el tubo central o la orilla de la escalera) y a la huella, y llega hasta 1/8" abajo
 * del pasamanos. Abre hacia adelante (hacia afuera de la escalera).
 *
 * Aqui se arma en coordenadas de la puerta: u a lo ancho (0 = una orilla, ancho = la otra), v hacia arriba (0 = lo de
 * abajo de la puerta) y w el grueso (0 = cara de afuera, hacia donde abre; + hacia adentro de la escalera). Cada
 * escalera pasa esas piezas a sus propias coordenadas (StraightStair / HelicalRail).
 */
final class StairDoor {

    private StairDoor() {
    }

    /** Luz contra los postes, el tubo, la huella y el pasamanos: 1/8". */
    static final double GAP_CM = DoorLeaves.GAP_CM;

    /** Piezas de la puerta. */
    static final int PART_FRAME = 0, PART_INFILL = 1, PART_HINGE = 2, PART_LOCK = 3;

    /** Puerta de abajo (inicio) o de arriba (final). */
    static final int BOTTOM = 0, TOP = 1;

    /** Caja de la puerta en sus coordenadas (u, v, w). */
    static final class Box {
        int part;
        double u0, u1, v0, v1, w0, w1;
        boolean round;
    }

    static final class Door {
        int which;
        double width, height, depth, face;
        /** Orilla de las bisagras: 0 = u = 0, 1 = u = ancho. */
        int hingeEdge;
        /** Donde van las bisagras (texto) y nombre de la puerta. */
        String hingeOn = "";
        String name = "";
        final List<Box> boxes = new ArrayList<>();
        Hardware.HingeType hinge;
        int hingeCount;
        double hingeMargin;
        double[] hingeCenters = new double[0];
        Hardware.LockType lock;
        double lockV;
        boolean plateOn;
        double plateW, plateH, plateT;
        int bars;
        double barGap;
        final List<Double> frameLens = new ArrayList<>();
        final List<Double> infillLens = new ArrayList<>();
        final List<ProjectModel.CutPiece> rows = new ArrayList<>();
        double hardwareCost;
        String info = "";
    }

    static String name(int which) {
        return which == BOTTOM ? "Puerta de abajo" : "Puerta de arriba";
    }

    private static String len(ProjectModel m, double cm) {
        return LocalizationHelper.formatShortLength(cm, m == null ? ProjectModel.UnitSystem.METRIC : m.unitSystem);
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

    private static Box box(int part, double u0, double u1, double v0, double v1, double w0, double w1) {
        Box b = new Box();
        b.part = part;
        b.u0 = Math.min(u0, u1);
        b.u1 = Math.max(u0, u1);
        b.v0 = Math.min(v0, v1);
        b.v1 = Math.max(v0, v1);
        b.w0 = Math.min(w0, w1);
        b.w1 = Math.max(w0, w1);
        return b;
    }

    /**
     * Arma la puerta: ancho y alto por fuera de su marco (ya con la luz de 1/8" descontada), orilla de las bisagras y
     * donde van (texto). null si no cabe.
     */
    static Door build(ProjectModel m, int which, double width, double height, int hingeEdge, String hingeOn) {
        ProjectModel.MatSpec ds = m.doorSpec();
        double f = Math.max(0.3, ds.faceCm);
        double dp = Math.max(0.3, ds.depthCm);
        if (width < 2.0 * f + 2.0 || height < 2.0 * f + 2.0) return null;
        Door d = new Door();
        d.which = which;
        d.name = name(which);
        d.width = width;
        d.height = height;
        d.face = f;
        d.depth = dp;
        d.hingeEdge = hingeEdge == 1 ? 1 : 0;
        d.hingeOn = hingeOn == null ? "" : hingeOn;
        double W = width;
        double H = height;
        String who = d.name;

        // ---- Marco: 4 piezas (a inglete o a tope, como el marco de las puertas del rectangulo) ----
        if (m.frameMitreCut) {
            String c = "Ext. A/B: 45° tubo (45° tronz.), inglete";
            addFrame(m, d, ds, 2, W, who + ": horizontal (arriba y abajo) | " + c);
            addFrame(m, d, ds, 2, H, who + ": vertical (los dos lados) | " + c);
            d.boxes.add(box(PART_FRAME, 0, W, 0, f, 0, dp));
            d.boxes.add(box(PART_FRAME, 0, W, H - f, H, 0, dp));
            d.boxes.add(box(PART_FRAME, 0, f, f, H - f, 0, dp));
            d.boxes.add(box(PART_FRAME, W - f, W, f, H - f, 0, dp));
        } else {
            String c = "Ext. A/B: 90° tubo (0° tronz.)";
            addFrame(m, d, ds, 2, W, who + ": cabezal (arriba y abajo) | " + c);
            addFrame(m, d, ds, 2, Math.max(1.0, H - 2.0 * f), who + ": lateral (los dos lados, entre los cabezales) | " + c);
            d.boxes.add(box(PART_FRAME, 0, W, 0, f, 0, dp));
            d.boxes.add(box(PART_FRAME, 0, W, H - f, H, 0, dp));
            d.boxes.add(box(PART_FRAME, 0, f, f, H - f, 0, dp));
            d.boxes.add(box(PART_FRAME, W - f, W, f, H - f, 0, dp));
        }

        // ---- Bisagras: repartidas parejo en la orilla de las bisagras, en la luz contra el poste / tubo ----
        double hu = d.hingeEdge == 0 ? -GAP_CM / 2.0 : W + GAP_CM / 2.0;
        if (m.hwHingeType > 0 && m.hwHingeType <= Hardware.HINGES.length) {
            Hardware.HingeType h = Hardware.HINGES[m.hwHingeType - 1];
            d.hinge = h;
            int k = Math.max(1, Math.min(6, m.hwHingeCount));
            while (k > 1 && k * h.len > H - 2.0) k--;
            d.hingeCount = k;
            double mg = Math.max(0.0, m.hwHingeMarginCm);
            mg = Math.min(mg, Math.max(0.0, (H - k * h.len) / 2.0));
            d.hingeMargin = mg;
            d.hingeCenters = new double[k];
            if (k == 1) {
                d.hingeCenters[0] = H / 2.0;
            } else {
                double c0 = mg + h.len / 2.0;
                double c1 = H - mg - h.len / 2.0;
                for (int i = 0; i < k; i++) d.hingeCenters[i] = c0 + (c1 - c0) * i / (k - 1);
            }
            for (double c : d.hingeCenters) {
                Box b;
                if (h.barrel) {
                    b = box(PART_HINGE, hu - h.width / 2.0, hu + h.width / 2.0, c - h.len / 2.0, c + h.len / 2.0,
                            -h.width, 0.0);
                    b.round = true;
                } else {
                    b = box(PART_HINGE, hu - h.width / 2.0, hu + h.width / 2.0, c - h.len / 2.0, c + h.len / 2.0,
                            -Math.max(0.15, h.thick), 0.0);
                }
                d.boxes.add(b);
            }
            d.hardwareCost += k * Math.max(0.0, m.hwHingePrice);
        }

        // ---- Chapa / picaporte: en la orilla que abre, al ras de la cara de afuera del marco, con su base ----
        double plateU0 = 0.0, plateU1 = 0.0, plateV0 = 0.0, plateV1 = 0.0;
        if (m.hwLockType > 0 && m.hwLockType <= Hardware.LOCKS.length) {
            Hardware.LockType t = Hardware.LOCKS[m.hwLockType - 1];
            d.lock = t;
            boolean freeAtW = d.hingeEdge == 0;
            double want = Math.max(0.0, m.hwLockHeightCm) - GAP_CM;
            if (want > H) want = H * 0.55;
            double lo = f + t.baseH / 2.0 + 0.5;
            double hi = H - f - t.baseH / 2.0 - 0.5;
            double v = hi > lo ? Math.max(lo, Math.min(hi, want)) : H / 2.0;
            d.lockV = v;
            double bodyD = t.bodyD > 0.1 ? t.bodyD : 2.5;
            double bu0 = freeAtW ? W - t.bodyW : 0.0;
            d.boxes.add(box(PART_LOCK, bu0, bu0 + t.bodyW, v - t.bodyH / 2.0, v + t.bodyH / 2.0, -bodyD, 0.0));
            // Contra: sobre el poste / tubo / orilla de enfrente, a la misma altura.
            double cw;
            double ch;
            double cd;
            switch (t.kind) {
                case Hardware.LOCK_BAR: cw = 3.2; ch = t.bodyH * 0.9; cd = t.bodyD * 0.75; break;
                case Hardware.LOCK_BOX: cw = 3.6; ch = t.bodyH; cd = t.bodyD; break;
                case Hardware.LOCK_LATCH: cw = 2.5; ch = 2.8; cd = 1.6; break;
                case Hardware.LOCK_BOLT:
                case Hardware.LOCK_PADBOLT: cw = 3.4; ch = t.bodyH * 1.2; cd = 0.2; break;
                default: cw = 2.5; ch = 7.0; cd = 0.15; break;
            }
            double cu0 = freeAtW ? W + GAP_CM : -GAP_CM - cw;
            d.boxes.add(box(PART_LOCK, cu0, cu0 + cw, v - ch / 2.0, v + ch / 2.0, -Math.max(0.15, cd), 0.0));
            double pw = t.baseW - f;
            d.plateW = Math.max(0.0, pw);
            d.plateH = t.baseH;
            d.plateOn = pw > 0.3 && W - 2.0 * f > pw + 1.0;
            d.plateT = Math.max(0.1, gaugeMm(m.doorGauge, 3.0) / 10.0);
            if (d.plateOn) {
                plateU0 = freeAtW ? W - f - pw : f;
                plateU1 = plateU0 + pw;
                plateV0 = v - t.baseH / 2.0;
                plateV1 = v + t.baseH / 2.0;
                d.boxes.add(box(PART_LOCK, plateU0, plateU1, plateV0, plateV1, (dp - d.plateT) / 2.0, (dp + d.plateT) / 2.0));
            }
            d.hardwareCost += Math.max(0.0, m.hwLockPrice);
        }

        // ---- Relleno: postes verticales repartidos parejo por dentro del marco ----
        ProjectModel.MatSpec is = m.stairDoorInfSpec();
        double bf = Math.max(0.3, is.faceCm);
        double bdp = Math.max(0.3, Math.min(dp, is.depthCm));
        double inW = W - 2.0 * f;
        double inH = H - 2.0 * f;
        int nb;
        int maxBars = Math.max(0, (int) Math.floor((inW - 1.0) / (bf + 1.0)));
        if (m.stairDoorBars > 0) {
            nb = Math.min(m.stairDoorBars, maxBars);
        } else {
            // Automatico: que no queden mas de 10 cm libres entre poste y poste.
            nb = Math.max(0, (int) Math.ceil((inW - 10.0) / (bf + 10.0)));
            nb = Math.min(nb, maxBars);
        }
        d.bars = nb;
        d.barGap = nb > 0 ? (inW - nb * bf) / (nb + 1.0) : inW;
        List<Double> whole = new ArrayList<>();
        List<Double> cut = new ArrayList<>();
        double w0 = (dp - bdp) / 2.0;
        for (int i = 1; i <= nb; i++) {
            double uc = f + i * d.barGap + (i - 0.5) * bf;
            double a = uc - bf / 2.0;
            double b = uc + bf / 2.0;
            boolean hit = d.plateOn && b > plateU0 + 0.05 && a < plateU1 - 0.05;
            if (!hit) {
                d.boxes.add(box(PART_INFILL, a, b, f, H - f, w0, w0 + bdp));
                whole.add(inH);
                continue;
            }
            // La base de la chapa corta el poste: queda en dos partes (abajo y arriba de la base).
            double l1 = plateV0 - f;
            double l2 = (H - f) - plateV1;
            if (l1 >= 1.0) {
                d.boxes.add(box(PART_INFILL, a, b, f, plateV0, w0, w0 + bdp));
                cut.add(l1);
            }
            if (l2 >= 1.0) {
                d.boxes.add(box(PART_INFILL, a, b, plateV1, H - f, w0, w0 + bdp));
                cut.add(l2);
            }
        }
        d.infillLens.addAll(whole);
        d.infillLens.addAll(cut);
        if (!whole.isEmpty()) {
            addRows(d, "Relleno puerta", is.profileName, whole, who + ": poste del relleno, vertical, por dentro de su marco | "
                    + "Corte recto 90° en ambos extremos", "RP");
        }
        if (!cut.isEmpty()) {
            addRows(d, "Relleno puerta", is.profileName, cut, who + ": poste del relleno partido por la base de la chapa | "
                    + "Corte recto 90° en ambos extremos (" + Hardware.PLATE_CUT_NOTE + ")", "RP");
        }

        // ---- Aditamentos en la lista ----
        if (d.hinge != null) {
            StringBuilder pos = new StringBuilder();
            for (int i = 0; i < d.hingeCenters.length; i++) {
                if (i > 0) pos.append(", ");
                pos.append(len(m, d.hingeCenters[i]));
            }
            String desc = String.format(Locale.US, "%s | Pieza comprada | %s: en %s, en la luz de 1/8\" | A %s de las "
                            + "esquinas | Centros a %s de la orilla de abajo de la puerta | Abre hacia adelante",
                    d.hinge.name, who, d.hingeOn, len(m, d.hingeMargin), pos);
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Aditam.", d.hinge.barrel ? "Bisagra tubular" : "Bisagra de libro",
                    d.hingeCount, d.hinge.len, desc, 0, 0, 0, 0);
            p.label = "AB1";
            p.number = 1;
            d.rows.add(p);
        }
        if (d.lock != null) {
            String desc = String.format(Locale.US, "%s | Pieza comprada | %s: orilla que abre (contraria a las bisagras), "
                            + "centro a %s de la huella | Al ras de la cara de afuera del marco de la puerta | Con su contra",
                    d.lock.name, who, len(m, d.lockV + GAP_CM));
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Aditam.", "Chapa", 1, d.lock.bodyW, desc, 0, 0, 0, 0);
            p.label = "AC1";
            p.number = 1;
            d.rows.add(p);
            if (d.plateOn) {
                String pd = String.format(Locale.US,
                        "%s: %s x %s, espesor %.1f mm (el del material de la puerta) | %s: desde la cara interna del marco "
                                + "hacia adentro, centrada a %s de la huella | %s de base + %s de cara del marco = %s",
                        d.lock.baseName, len(m, d.plateW), len(m, d.plateH), d.plateT * 10.0, who,
                        len(m, d.lockV + GAP_CM), len(m, d.plateW), len(m, f), len(m, d.lock.baseW));
                ProjectModel.CutPiece b = new ProjectModel.CutPiece("Base", d.lock.baseName, 1, d.plateH, pd, 0, 0, 0, 0);
                b.label = "BC1";
                b.number = 1;
                d.rows.add(b);
            }
        }

        StringBuilder in = new StringBuilder();
        in.append(String.format(Locale.US, "%s: %s de ancho x %s de alto (marco %s%s), con 1/8\" de luz a los lados, a la "
                        + "huella y abajo del pasamanos; abre hacia adelante | Bisagras en %s",
                who, len(m, W), len(m, H), ds.profileName,
                ds.gauge == null || ds.gauge.isEmpty() ? "" : " " + ds.gauge, d.hingeOn));
        if (nb > 0) {
            in.append(String.format(Locale.US, " | %d poste(s) de relleno %s a %s libres", nb, is.profileName,
                    len(m, d.barGap)));
        }
        if (d.hinge != null) in.append(String.format(Locale.US, " | %d bisagra(s)", d.hingeCount));
        if (d.lock != null) in.append(" | ").append(d.lock.name);
        d.info = in.toString();
        return d;
    }

    private static void addFrame(ProjectModel m, Door d, ProjectModel.MatSpec ds, int qty, double len, String desc) {
        for (int i = 0; i < qty; i++) d.frameLens.add(len);
        List<Double> l = new ArrayList<>();
        for (int i = 0; i < qty; i++) l.add(len);
        addRows(d, "Puerta", ds.profileName, l, desc + " | 1/8\" de luz con los postes / orillas y la huella", "PT");
    }

    /** Filas agrupadas por largo (a 1 mm). */
    private static void addRows(Door d, String group, String profile, List<Double> lens, String desc, String prefix) {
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
        int base = 0;
        for (ProjectModel.CutPiece p : d.rows) if (group.equals(p.group)) base++;
        for (int i = 0; i < g.size(); i++) {
            ProjectModel.CutPiece p = new ProjectModel.CutPiece(group, profile, (int) g.get(i)[1], g.get(i)[0], desc,
                    0, 0, 0, 0);
            p.label = prefix + (base + i + 1);
            p.number = base + i + 1;
            d.rows.add(p);
        }
    }

    /**
     * Filas de la lista de todas las puertas, numeradas por grupo (PT1, PT2..., RP1..., AB1, AC1, BC1). Las filas
     * iguales (mismo grupo, material, largo y descripcion) se juntan.
     */
    static List<ProjectModel.CutPiece> rows(List<Door> doors) {
        List<ProjectModel.CutPiece> out = new ArrayList<>();
        String[] order = {"Puerta", "Relleno puerta", "Aditam.", "Base"};
        for (String g : order) {
            for (Door d : doors) {
                for (ProjectModel.CutPiece p : d.rows) {
                    if (!g.equals(p.group)) continue;
                    ProjectModel.CutPiece same = null;
                    for (ProjectModel.CutPiece q : out) {
                        if (q.group.equals(p.group) && String.valueOf(q.profileName).equals(String.valueOf(p.profileName))
                                && Math.abs(q.lengthCm - p.lengthCm) < 0.05
                                && String.valueOf(q.cutAngles).equals(String.valueOf(p.cutAngles))) {
                            same = q;
                            break;
                        }
                    }
                    if (same != null) {
                        same.quantity += p.quantity;
                    } else {
                        ProjectModel.CutPiece c = new ProjectModel.CutPiece(p.group, p.profileName, p.quantity, p.lengthCm,
                                p.cutAngles, 0, 0, 0, 0);
                        c.label = p.label;
                        out.add(c);
                    }
                }
            }
        }
        java.util.Map<String, Integer> cnt = new java.util.HashMap<>();
        for (ProjectModel.CutPiece p : out) {
            String pre = p.label == null ? "P" : p.label.replaceAll("[0-9]", "");
            int c = cnt.containsKey(pre) ? cnt.get(pre) + 1 : 1;
            cnt.put(pre, c);
            p.label = pre + c;
            p.number = c;
        }
        return out;
    }

    /** Compras: marco de las puertas y postes del relleno. */
    static List<HelicalRail.Stock> stocks(ProjectModel m, List<Door> doors) {
        List<HelicalRail.Stock> out = new ArrayList<>();
        if (doors.isEmpty()) return out;
        ProjectModel.MatSpec ds = m.doorSpec();
        HelicalRail.Stock sf = new HelicalRail.Stock();
        sf.title = doors.size() > 1 ? "Marco de las puertas de la escalera" : "Marco de la puerta de la escalera";
        sf.profileDesc = ds.profileName + (ds.gauge == null || ds.gauge.isEmpty() ? "" : " (" + ds.gauge + ")");
        sf.stockLenCm = Math.max(50.0, m.frameStockLenM * 100.0);
        sf.price = m.doorPrice;
        for (Door d : doors) sf.pieces.addAll(d.frameLens);
        if (!sf.pieces.isEmpty()) out.add(sf);
        ProjectModel.MatSpec is = m.stairDoorInfSpec();
        HelicalRail.Stock si = new HelicalRail.Stock();
        si.title = doors.size() > 1 ? "Relleno de las puertas de la escalera" : "Relleno de la puerta de la escalera";
        si.profileDesc = is.profileName + (is.gauge == null || is.gauge.isEmpty() ? "" : " (" + is.gauge + ")");
        si.stockLenCm = Math.max(50.0, m.infillStockLenM * 100.0);
        si.price = m.stairDoorInfPrice;
        for (Door d : doors) si.pieces.addAll(d.infillLens);
        if (!si.pieces.isEmpty()) out.add(si);
        return out;
    }

    /** Bisagras y chapas de todas las puertas (piezas compradas). */
    static double hardwareCost(List<Door> doors) {
        double c = 0.0;
        if (doors != null) for (Door d : doors) c += d.hardwareCost;
        return c;
    }

    /** Puertas de la escalera actual (recta o helicoidal); lista vacia si no hay. */
    static List<Door> of(ProjectModel m) {
        if (m == null) return new ArrayList<>();
        if (m.shape.isStraightStair() && m.straightData != null) return m.straightData.doors;
        if (m.shape.isHelical() && m.helRailData != null) return m.helRailData.doors;
        return new ArrayList<>();
    }

    /** Puerta de abajo o de arriba de la escalera actual (null si no hay). */
    static Door find(ProjectModel m, int which) {
        for (Door d : of(m)) if (d.which == which) return d;
        return null;
    }

    /** Texto de las puertas para el resumen (vacio si no hay). */
    static String summary(List<Door> doors) {
        StringBuilder sb = new StringBuilder();
        for (Door d : doors) {
            if (sb.length() > 0) sb.append(" | ");
            sb.append(d.info);
        }
        return sb.toString();
    }
}
