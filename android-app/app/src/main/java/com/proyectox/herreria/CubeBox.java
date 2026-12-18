package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Plantilla de cubo / cajon (asadores, gabinetes, cajas rectangulares) con puerta al frente.
 * Java puro (sin Android): medidas, piezas para la vista 3D, renglones de la lista de cortes y la vista de frente
 * para el PDF.
 *
 * Armado:
 *  - Marco de arriba y marco de abajo: rectangulos completos (ancho x fondo) con las uniones a 45° (material del marco).
 *  - 4 postes verticales en las esquinas, entre los dos marcos, con cortes rectos y al ras de las esquinas
 *    (material de los postes: tubo, PTR cuadrado o rectangular).
 *  - Puerta al frente (mismo material del marco), con 1/8" de holgura alrededor. Si la puerta llena el hueco del frente
 *    (o casi), la cara del cubo hace de marco. Si es mas chica, se genera su marco (verticales del marco de abajo al de
 *    arriba y travesaños entre ellos), del mismo material.
 *  - Interior dibujado con el pincel: en la puerta, y en las paredes (los dos lados, atras y abajo llevan el mismo
 *    diseño, estirado a cada una). Arriba no lleva nada.
 *  - Patas opcionales (material de los postes) y soleras alrededor de las patas, por fuera, repartidas parejo.
 *
 * Coordenadas: centro del cubo (sin patas) en (0, 0, 0); x a la derecha, y hacia arriba, z hacia el frente
 * (el frente es z = +fondo/2).
 */
final class CubeBox {

    private CubeBox() {
    }

    /** Holgura de la puerta: 1/8" por cada lado. */
    static final double GAP_CM = 0.3175;
    /** Tamaño de la puerta, en % del hueco del frente (sube y baja de 5 en 5). */
    static final int PCT_MIN = 30;
    static final int PCT_MAX = 100;
    static final int PCT_STEP = 5;
    /** Patas y distancia de la solera al piso: de 5 en 5 cm. */
    static final double LEG_STEP_CM = 5.0;
    static final double LEG_MAX_CM = 150.0;

    static final int K_POST = 0;
    static final int K_RAIL = 1;
    static final int K_DOOR_FRAME = 2;
    static final int K_DOOR = 3;
    static final int K_LEG = 4;
    static final int K_SKIRT = 5;
    /** Parrilla elevadiza: PTR de 1" que suben, parrilla (marco y varillas), guias en C y sus uniones. */
    static final int K_GRILL_POST = 6;
    static final int K_GRILL = 7;
    static final int K_GUIDE = 8;

    /** PTR de 1", varilla cuadrada de 1/2" y 1/4", PTR en C de 1 1/4" (guia de 10 cm), barra redonda de 5/8". */
    static final double GRILL_POST = 2.54;
    static final double GRILL_FRAME = 1.27;
    static final double GRILL_ROD = 0.635;
    static final double GRILL_C = 3.175;
    static final double GRILL_C_LEN = 10.0;
    static final double GRILL_BAR_R = 0.79;
    static final double GRILL_STEP_CM = 5.0;

    /** Caras donde se dibuja: 0 = puerta, 1 = lado izquierdo, 2 = lado derecho, 3 = atras, 4 = abajo. */
    static final String[] PANEL_NAMES = {"puerta", "lado izquierdo", "lado derecho", "parte de atrás", "parte de abajo"};

    /** Pieza alineada con los ejes (caja), para la vista 3D. */
    static final class Part {
        double x0, x1, y0, y1, z0, z1;
        int kind;
        boolean round;
        /** Eje a lo largo de la pieza ('x', 'y' o 'z'). */
        char axis;
    }

    /** Hueco de una cara: centro, ejes (x y y de la cara vista desde afuera, n hacia afuera) y medidas. */
    static final class Panel {
        int index;
        double w, h;
        double[] o, ex, ey, n;

        double[] at(double x, double y) {
            return new double[]{o[0] + ex[0] * x + ey[0] * y, o[1] + ex[1] * x + ey[1] * y, o[2] + ex[2] * x + ey[2] * y};
        }
    }

    /** Barra del interior ya llevada a 3D: eje de a hasta b, ancho de cara a lo largo de 'across', fondo sobre 'nrm'. */
    static final class Bar {
        double[] a, b, across, nrm;
        double face, depth;
        boolean alt, round, solera;
        int panel;
        int stroke = -1;
        int member = -1;
    }

    static final class Data {
        double W, H, D;
        /** Poste: a lo ancho (x) y a lo hondo (z). */
        double pf, pd;
        boolean postRound;
        /** Marco: cara (alto del perfil, lo que se ve de frente) y fondo (hacia adentro). */
        double fc, fd;
        /** Hueco del frente entre postes y entre marcos de arriba y abajo. */
        double openW, openH;
        double doorW, doorH;
        /** Centro de la puerta (y). */
        double doorCy;
        /** true = se generan los verticales / los travesaños del marco de la puerta. */
        boolean jambs, heads;
        int pct;
        /** Patas y soleras de las patas. */
        double leg;
        int skirtN;
        double skirtW, skirtT;
        final List<Double> skirtCuts = new ArrayList<>();
        final List<Part> parts = new ArrayList<>();
        final Panel[] panels = new Panel[5];
        final List<Bar> bars = new ArrayList<>();
        /** Parrilla elevadiza: barra y manivela (cilindros {eje, a, b, radio, desde, hasta}) y eslabones de las cadenas. */
        boolean grill;
        double grillPost, grillY, grillW, grillD, barY;
        int grillRods;
        final List<double[]> grillCyl = new ArrayList<>();
        final List<Bar> chain = new ArrayList<>();
        final List<Double> grillPostCuts = new ArrayList<>();
        /** Piezas del interior agrupadas por largo, cortes y material (para la lista). */
        final Map<String, ProjectModel.CutPiece> innerRows = new LinkedHashMap<>();
        String info = "";

        /** Piso (abajo de las patas, o del marco de abajo si no hay patas). */
        double floorY() {
            return -H / 2.0 - leg;
        }
    }

    private static String len(ProjectModel m, double cm) {
        return LocalizationHelper.formatShortLength(cm, m.unitSystem);
    }

    private static Part box(int kind, char axis, double x0, double x1, double y0, double y1, double z0, double z1) {
        Part p = new Part();
        p.kind = kind;
        p.axis = axis;
        p.x0 = x0;
        p.x1 = x1;
        p.y0 = y0;
        p.y1 = y1;
        p.z0 = z0;
        p.z1 = z1;
        return p;
    }

    private static Panel panel(int idx, double w, double h, double[] o, double[] ex, double[] ey, double[] n) {
        Panel p = new Panel();
        p.index = idx;
        p.w = Math.max(1.0, w);
        p.h = Math.max(1.0, h);
        p.o = o;
        p.ex = ex;
        p.ey = ey;
        p.n = n;
        return p;
    }

    /** Arma el cubo: medidas, piezas 3D, interior, lista de cortes y vista de frente (outer / innerSegments). */
    static void build(ProjectModel m) {
        Data d = new Data();
        ProjectModel.MatSpec ps = m.postSpec();
        d.postRound = ps.round;
        d.pf = Math.max(0.5, ps.faceCm);
        d.pd = Math.max(0.5, ps.round ? ps.faceCm : ps.depthCm);
        d.fc = Math.max(0.3, m.frameFaceCm);
        d.fd = Math.max(0.3, m.frameDepthCm);
        if (m.isOuterMeasure) {
            d.W = Math.max(10.0, m.widthCm);
            d.H = Math.max(10.0, m.heightCm);
            d.D = Math.max(10.0, m.cubeDepthCm);
        } else {
            d.W = Math.max(10.0, m.widthCm + 2.0 * d.pf);
            d.H = Math.max(10.0, m.heightCm + 2.0 * d.fc);
            d.D = Math.max(10.0, m.cubeDepthCm + 2.0 * d.pd);
        }
        // No puede ser mas chico que dos postes / dos marcos.
        d.W = Math.max(d.W, 2.0 * Math.max(d.pf, d.fd) + 4.0);
        d.D = Math.max(d.D, 2.0 * Math.max(d.pd, d.fd) + 4.0);
        d.H = Math.max(d.H, 2.0 * d.fc + 4.0);
        m.innerWidthCm = d.W - 2.0 * d.pf;
        m.innerHeightCm = d.H - 2.0 * d.fc;

        double hw = d.W / 2.0;
        double hh = d.H / 2.0;
        double hd = d.D / 2.0;
        d.openW = d.W - 2.0 * d.pf;
        d.openH = d.H - 2.0 * d.fc;
        double g = GAP_CM;

        // ---- Marcos de arriba y de abajo: rectangulos completos con uniones a 45° ----
        for (int sy = -1; sy <= 1; sy += 2) {
            double ya = sy * hh;
            double yb = sy * (hh - d.fc);
            for (int sz = -1; sz <= 1; sz += 2) {
                d.parts.add(box(K_RAIL, 'x', -hw, hw, ya, yb, sz * hd, sz * (hd - d.fd)));
            }
            for (int sx = -1; sx <= 1; sx += 2) {
                d.parts.add(box(K_RAIL, 'z', sx * hw, sx * (hw - d.fd), ya, yb, -hd, hd));
            }
        }
        // ---- Postes de las esquinas: entre los dos marcos, al ras de las esquinas ----
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                Part p = box(K_POST, 'y', sx * hw, sx * (hw - d.pf), -hh + d.fc, hh - d.fc, sz * hd, sz * (hd - d.pd));
                p.round = d.postRound;
                d.parts.add(p);
            }
        }

        // ---- Puerta: tamaño pedido; si no cabe el marco de la puerta a un lado, la puerta llena ese sentido ----
        int pct = Math.max(PCT_MIN, Math.min(PCT_MAX, m.cubeDoorPct));
        d.pct = pct;
        double fullW = Math.max(2.0, d.openW - 2.0 * g);
        double fullH = Math.max(2.0, d.openH - 2.0 * g);
        double dw = fullW * pct / 100.0;
        double dh = fullH * pct / 100.0;
        double roomX = (d.openW - dw - 2.0 * g) / 2.0;
        double roomY = (d.openH - dh - 2.0 * g) / 2.0;
        d.jambs = roomX >= d.fc;
        d.heads = roomY >= d.fc;
        if (!d.jambs) dw = fullW;
        if (!d.heads) dh = fullH;
        dw = Math.max(dw, 2.0 * d.fc + 2.0);
        dh = Math.max(dh, 2.0 * d.fc + 2.0);
        d.doorW = dw;
        d.doorH = dh;
        d.doorCy = 0.0;
        double zf0 = hd - d.fd;
        double zf1 = hd;
        if (d.jambs) {
            for (int s = -1; s <= 1; s += 2) {
                double xin = s * (dw / 2.0 + g);
                d.parts.add(box(K_DOOR_FRAME, 'y', xin, xin + s * d.fc, -hh + d.fc, hh - d.fc, zf0, zf1));
            }
        }
        if (d.heads) {
            double xa = d.jambs ? -(dw / 2.0 + g) : -hw + d.pf;
            for (int s = -1; s <= 1; s += 2) {
                double yin = d.doorCy + s * (dh / 2.0 + g);
                d.parts.add(box(K_DOOR_FRAME, 'x', xa, -xa, yin, yin + s * d.fc, zf0, zf1));
            }
        }
        double dl = -dw / 2.0;
        double dr = dw / 2.0;
        double db = d.doorCy - dh / 2.0;
        double dt = d.doorCy + dh / 2.0;
        d.parts.add(box(K_DOOR, 'x', dl, dr, db, db + d.fc, zf0, zf1));
        d.parts.add(box(K_DOOR, 'x', dl, dr, dt - d.fc, dt, zf0, zf1));
        d.parts.add(box(K_DOOR, 'y', dl, dl + d.fc, db, dt, zf0, zf1));
        d.parts.add(box(K_DOOR, 'y', dr - d.fc, dr, db, dt, zf0, zf1));

        // ---- Patas y soleras alrededor de las patas ----
        d.leg = Math.max(0.0, Math.min(LEG_MAX_CM, m.cubeLegCm));
        if (d.leg > 0.0) {
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    Part p = box(K_LEG, 'y', sx * hw, sx * (hw - d.pf), -hh - d.leg, -hh, sz * hd, sz * (hd - d.pd));
                    p.round = d.postRound;
                    d.parts.add(p);
                }
            }
            d.skirtW = Math.max(0.3, Math.max(m.cubeSkirtThickIn, m.cubeSkirtWidthIn) * 2.54);
            d.skirtT = Math.max(0.1, Math.min(m.cubeSkirtThickIn, m.cubeSkirtWidthIn) * 2.54);
            int n = Math.max(0, Math.min(10, m.cubeSkirtCount));
            double floor = d.floorY();
            double first = Math.max(0.0, m.cubeSkirtFloorCm);
            // Lo que no quepa abajo del marco de abajo no se pone.
            while (n > 0 && first + (n - 1) * ((d.leg - first) / n) + d.skirtW > d.leg - 0.5) n--;
            d.skirtN = n;
            if (n > 0) {
                double step = (d.leg - first) / n;
                double t = d.skirtT;
                for (int k = 0; k < n; k++) {
                    double y0 = floor + first + k * step;
                    double y1 = y0 + d.skirtW;
                    // Por fuera de las patas: frente y atras de lado a lado (cubren las puntas de las de los lados).
                    d.parts.add(box(K_SKIRT, 'x', -hw - t, hw + t, y0, y1, hd, hd + t));
                    d.parts.add(box(K_SKIRT, 'x', -hw - t, hw + t, y0, y1, -hd - t, -hd));
                    d.parts.add(box(K_SKIRT, 'z', hw, hw + t, y0, y1, -hd, hd));
                    d.parts.add(box(K_SKIRT, 'z', -hw - t, -hw, y0, y1, -hd, hd));
                    d.skirtCuts.add(d.W + 2.0 * t);
                    d.skirtCuts.add(d.W + 2.0 * t);
                    d.skirtCuts.add(d.D);
                    d.skirtCuts.add(d.D);
                }
            }
        }

        buildGrill(m, d);

        // ---- Caras donde se dibuja con el pincel ----
        double cSide = Math.min(d.pf, d.fd) / 2.0;
        double cBack = Math.min(d.pd, d.fd) / 2.0;
        d.panels[0] = panel(0, dw - 2.0 * d.fc, dh - 2.0 * d.fc, new double[]{0.0, d.doorCy, hd - d.fd / 2.0},
                new double[]{1, 0, 0}, new double[]{0, 1, 0}, new double[]{0, 0, 1});
        d.panels[1] = panel(1, d.D - 2.0 * d.pd, d.openH, new double[]{-hw + cSide, 0.0, 0.0},
                new double[]{0, 0, 1}, new double[]{0, 1, 0}, new double[]{-1, 0, 0});
        d.panels[2] = panel(2, d.D - 2.0 * d.pd, d.openH, new double[]{hw - cSide, 0.0, 0.0},
                new double[]{0, 0, -1}, new double[]{0, 1, 0}, new double[]{1, 0, 0});
        d.panels[3] = panel(3, d.openW, d.openH, new double[]{0.0, 0.0, -hd + cBack},
                new double[]{-1, 0, 0}, new double[]{0, 1, 0}, new double[]{0, 0, -1});
        d.panels[4] = panel(4, d.W - 2.0 * d.fd, d.D - 2.0 * d.fd, new double[]{0.0, -hh + d.fc / 2.0, 0.0},
                new double[]{1, 0, 0}, new double[]{0, 0, 1}, new double[]{0, -1, 0});

        List<ProjectModel.CutPiece> doorPieces = buildInfill(m, d);

        addCutRows(m, d);
        buildFrontView(m, d, doorPieces);

        StringBuilder info = new StringBuilder();
        info.append(String.format(Locale.US, "Cubo %s x %s x %s (ancho x alto x fondo, exterior)",
                len(m, d.W), len(m, d.H), len(m, d.D)));
        if (d.grill) {
            info.append(String.format(Locale.US, " | Parrilla %s x %s a %s sobre el cubo, %d varillas, PTR de %s",
                    len(m, d.grillW), len(m, d.grillD), len(m, d.grillY - d.H / 2.0), d.grillRods,
                    len(m, d.grillPost)));
        }
        if (d.leg > 0.0) {
            info.append(String.format(Locale.US, " | Patas de %s (alto total %s)", len(m, d.leg), len(m, d.H + d.leg)));
            if (d.skirtN > 0) {
                info.append(String.format(Locale.US, " | %d solera(s) alrededor de las patas, la de abajo a %s del piso",
                        d.skirtN, len(m, Math.max(0.0, m.cubeSkirtFloorCm))));
            }
        }
        info.append(String.format(Locale.US, "\nPuerta %d%%: %s x %s con 1/8\" de holgura", pct, len(m, d.doorW),
                len(m, d.doorH)));
        if (!d.jambs && !d.heads) {
            info.append(" | La cara del cubo hace de marco de la puerta");
        } else {
            info.append(" | Marco de la puerta: ");
            if (d.jambs) info.append("verticales");
            if (d.jambs && d.heads) info.append(" y ");
            if (d.heads) info.append("travesaños");
            info.append(" del mismo material");
        }
        d.info = info.toString();
        m.cubeData = d;
        if (m.customStrokes.isEmpty()) {
            m.clearSpacingCm = 0.0;
            m.spacingAdvisory = d.info;
        } else {
            m.spacingAdvisory = d.info + "\n" + m.spacingAdvisory;
        }
        m.cornerAngleSummary = "Cubo / cajón: marcos de arriba y abajo a 45°, postes rectos entre los marcos, puerta a 45°";
    }

    /** Interior del pincel: la puerta y las 4 paredes (mismo diseño). Devuelve las piezas de la puerta (para el PDF). */
    private static List<ProjectModel.CutPiece> buildInfill(ProjectModel m, Data d) {
        m.clearSpacingCm = 0.0;
        List<ProjectModel.CutPiece> doorPieces = new ArrayList<>();
        if (m.customStrokes.isEmpty()) return doorPieces;
        int[] cap = {40};
        for (int pi = 0; pi < d.panels.length; pi++) {
            Panel p = d.panels[pi];
            int face = pi == 0 ? 0 : 1;
            List<ProjectModel.CutPiece> segs = GeometryEngine.cubePanelPieces(m, face, p.w, p.h, cap);
            // Piezas borradas solo en esta pared.
            for (int k = segs.size() - 1; k >= 0; k--) {
                ProjectModel.CutPiece s = segs.get(k);
                if (s.sourceStrokeIndex < 0 || s.sourceStrokeIndex >= m.customStrokes.size()) continue;
                if (m.customStrokes.get(s.sourceStrokeIndex).cubeSkips.contains(pi * 100000 + s.generatedMemberIndex)) {
                    segs.remove(k);
                }
            }
            if (pi == 0) doorPieces.addAll(segs);
            for (ProjectModel.CutPiece s : segs) {
                double dx = s.x2 - s.x1;
                double dy = s.y2 - s.y1;
                double l = Math.hypot(dx, dy);
                if (l < 0.1) continue;
                Bar b = new Bar();
                b.panel = pi;
                b.a = p.at(s.x1, s.y1);
                b.b = p.at(s.x2, s.y2);
                double ux = dx / l;
                double uy = dy / l;
                // Perpendicular en el plano de la cara.
                b.across = new double[]{p.ex[0] * -uy + p.ey[0] * ux, p.ex[1] * -uy + p.ey[1] * ux,
                        p.ex[2] * -uy + p.ey[2] * ux};
                b.nrm = p.n;
                b.face = Math.max(0.3, m.faceOf(s));
                b.depth = Math.max(0.3, m.depthOf(s));
                b.alt = s.alt;
                b.round = m.roundOf(s);
                b.solera = s.solera;
                b.stroke = s.sourceStrokeIndex;
                b.member = s.generatedMemberIndex;
                d.bars.add(b);
                // Lista: misma clave = mismo largo, cortes y material.
                addPieceRow(d, s);
            }
        }
        m.maxAllowedCopiesForActiveStroke = Math.max(1, cap[0]);
        return doorPieces;
    }

    private static void addPieceRow(Data d, ProjectModel.CutPiece s) {
        String key = (s.alt ? "A|" : "I|") + (s.spec != null ? s.spec.key() : s.profileName) + "|"
                + Math.round(s.lengthCm * 10.0) + "|" + s.cutAngles;
        ProjectModel.CutPiece r = d.innerRows.get(key);
        if (r == null) {
            r = new ProjectModel.CutPiece("Interior", s.profileName, 0, s.lengthCm, s.cutAngles, 0, 0, 0, 0);
            r.alt = s.alt;
            r.spec = s.spec;
            r.solera = s.solera;
            d.innerRows.put(key, r);
        }
        r.quantity++;
    }

    private static ProjectModel.CutPiece row(ProjectModel m, String profile, int qty, double len, String desc, String label,
                                             int number) {
        ProjectModel.CutPiece p = new ProjectModel.CutPiece("Marco", profile, qty, len, desc, 0, 0, 0, 0);
        p.label = label;
        p.number = number;
        m.cutList.add(p);
        return p;
    }

    private static void addCutRows(ProjectModel m, Data d) {
        String fp = m.frameProfileName;
        ProjectModel.MatSpec ps = m.postSpec();
        ProjectModel.CutPiece post = row(m, ps.profileName, 4, d.H - 2.0 * d.fc,
                "Poste de esquina | Arr/Abj: 90° tubo (0° tronz.) | Entre el marco de abajo y el de arriba, al ras de la esquina",
                "P1", 1);
        post.anchorPost = true;
        post.spec = ps;
        if (d.leg > 0.0) {
            ProjectModel.CutPiece leg = row(m, ps.profileName, 4, d.leg,
                    "Pata | Arr/Abj: 90° tubo (0° tronz.) | Debajo del marco de abajo, al ras de la esquina", "P2", 2);
            leg.anchorPost = true;
            leg.spec = ps;
        }
        int k = 1;
        row(m, fp, 4, d.W,
                "Marcos de arriba y de abajo: frente y atrás | 45° tubo (45° tronz.) en las dos puntas (inglete)",
                "M" + k, k);
        k++;
        row(m, fp, 4, d.D,
                "Marcos de arriba y de abajo: lados | 45° tubo (45° tronz.) en las dos puntas (inglete)",
                "M" + k, k);
        k++;
        if (d.jambs) {
            row(m, fp, 2, d.openH,
                    "Marco de la puerta: vertical | 90° tubo (0° tronz.) | Entre el marco de abajo y el de arriba",
                    "M" + k, k);
            k++;
        }
        if (d.heads) {
            double lh = d.jambs ? d.doorW + 2.0 * GAP_CM : d.openW;
            row(m, fp, 2, lh,
                    d.jambs ? "Marco de la puerta: travesaño | 90° tubo (0° tronz.) | Entre los verticales de la puerta"
                            : "Marco de la puerta: travesaño | 90° tubo (0° tronz.) | Entre postes",
                    "M" + k, k);
            k++;
        }
        row(m, fp, 2, d.doorW, "Puerta: horizontal | 45° tubo (45° tronz.) en las dos puntas (inglete)", "M" + k, k);
        k++;
        row(m, fp, 2, d.doorH, "Puerta: vertical | 45° tubo (45° tronz.) en las dos puntas (inglete)", "M" + k, k);
        // Interior (pincel): numerado del mas corto al mas largo.
        List<ProjectModel.CutPiece> inner = new ArrayList<>(d.innerRows.values());
        java.util.Collections.sort(inner, (a, b) -> Double.compare(a.lengthCm, b.lengthCm));
        int n = 1;
        for (ProjectModel.CutPiece r : inner) {
            r.number = n;
            r.label = String.valueOf(n);
            n++;
            m.cutList.add(r);
        }
        // Parrilla elevadiza con manivela.
        if (d.grill) addGrillRows(m, d);
        // Soleras alrededor de las patas (su propia lista de material).
        if (d.skirtN > 0) {
            String sd = "Solera alrededor de las patas, por fuera | 90° (0° tronz.)";
            ProjectModel.CutPiece a = new ProjectModel.CutPiece("Solera patas", m.cubeSkirtProfileName, 2 * d.skirtN,
                    d.W + 2.0 * d.skirtT, sd + " | Frente y atrás (cubren las puntas de los lados)", 0, 0, 0, 0);
            a.label = "S1";
            a.number = 1;
            m.cutList.add(a);
            ProjectModel.CutPiece b = new ProjectModel.CutPiece("Solera patas", m.cubeSkirtProfileName, 2 * d.skirtN,
                    d.D, sd + " | Lados (entre las de frente y atrás)", 0, 0, 0, 0);
            b.label = "S2";
            b.number = 2;
            m.cutList.add(b);
        }
    }

    private static double[][] rect(double x0, double y0, double x1, double y1) {
        double ax = Math.min(x0, x1), bx = Math.max(x0, x1);
        double ay = Math.min(y0, y1), by = Math.max(y0, y1);
        return new double[][]{{ax, ay}, {bx, ay}, {bx, by}, {ax, by}};
    }

    /** Vista de frente (para el PDF): postes y marcos del frente como "marco"; puerta, su marco y su interior aparte. */
    private static void buildFrontView(ProjectModel m, Data d, List<ProjectModel.CutPiece> doorPieces) {
        double hw = d.W / 2.0;
        double hh = d.H / 2.0;
        for (int s = -1; s <= 1; s += 2) {
            double xa = s * hw;
            double xb = s * (hw - d.pf);
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Marco", m.postSpec().profileName, 1, d.H - 2.0 * d.fc,
                    "Poste", (xa + xb) / 2.0, -hh + d.fc, (xa + xb) / 2.0, hh - d.fc);
            p.contour2D = rect(xa, -hh + d.fc, xb, hh - d.fc);
            p.label = "P1";
            p.number = 1;
            m.outerSegments.add(p);
            if (d.leg > 0.0) {
                ProjectModel.CutPiece lg = new ProjectModel.CutPiece("Marco", m.postSpec().profileName, 1, d.leg,
                        "Pata", (xa + xb) / 2.0, -hh - d.leg, (xa + xb) / 2.0, -hh);
                lg.contour2D = rect(xa, -hh - d.leg, xb, -hh);
                lg.label = "P2";
                lg.number = 2;
                m.outerSegments.add(lg);
            }
        }
        for (int s = -1; s <= 1; s += 2) {
            double ya = s * hh;
            double yb = s * (hh - d.fc);
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, d.W,
                    "Marco", -hw, (ya + yb) / 2.0, hw, (ya + yb) / 2.0);
            // Inglete en las dos esquinas (visto de frente se ve como trapecio).
            p.contour2D = new double[][]{{-hw, ya}, {hw, ya}, {hw - d.fc, yb}, {-hw + d.fc, yb}};
            p.label = "M1";
            p.number = 1;
            m.outerSegments.add(p);
        }
        for (Part pt : d.parts) {
            if (pt.kind != K_DOOR_FRAME && pt.kind != K_DOOR) continue;
            boolean vert = pt.axis == 'y';
            double cxm = (pt.x0 + pt.x1) / 2.0;
            double cym = (pt.y0 + pt.y1) / 2.0;
            double l = vert ? Math.abs(pt.y1 - pt.y0) : Math.abs(pt.x1 - pt.x0);
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Interior", m.frameProfileName, 1, l,
                    pt.kind == K_DOOR ? "Puerta" : "Marco de la puerta",
                    vert ? cxm : Math.min(pt.x0, pt.x1), vert ? Math.min(pt.y0, pt.y1) : cym,
                    vert ? cxm : Math.max(pt.x0, pt.x1), vert ? Math.max(pt.y0, pt.y1) : cym);
            if (pt.kind == K_DOOR) {
                double ax = Math.min(pt.x0, pt.x1), bx = Math.max(pt.x0, pt.x1);
                double ay = Math.min(pt.y0, pt.y1), by = Math.max(pt.y0, pt.y1);
                double f = d.fc;
                boolean bottom = !vert && Math.abs(ay - (d.doorCy - d.doorH / 2.0)) < 1e-6;
                boolean left = vert && Math.abs(ax + d.doorW / 2.0) < 1e-6;
                if (!vert && bottom) p.contour2D = new double[][]{{ax, ay}, {bx, ay}, {bx - f, by}, {ax + f, by}};
                else if (!vert) p.contour2D = new double[][]{{ax + f, ay}, {bx - f, ay}, {bx, by}, {ax, by}};
                else if (left) p.contour2D = new double[][]{{ax, ay}, {bx, ay + f}, {bx, by - f}, {ax, by}};
                else p.contour2D = new double[][]{{ax, ay + f}, {bx, ay}, {bx, by}, {ax, by - f}};
            } else {
                p.contour2D = rect(pt.x0, pt.y0, pt.x1, pt.y1);
            }
            p.widthCm = d.fc;
            m.innerSegments.add(p);
        }
        // Interior de la puerta (pincel), en su lugar de la vista de frente.
        for (ProjectModel.CutPiece s : doorPieces) {
            s.y1 += d.doorCy;
            s.y2 += d.doorCy;
            s.contour2D = null;
            m.innerSegments.add(s);
        }
    }

    // ------------------------------------------------------------------
    // Parrilla elevadiza con manivela (representacion)
    // ------------------------------------------------------------------

    /** Altura minima y maxima de la parrilla sobre el cubo, segun el largo de los PTR. */
    static double grillMinCm() {
        return 0.0;
    }

    static double grillMaxCm(double postCm) {
        return Math.max(0.0, postCm - 15.0);
    }

    private static void buildGrill(ProjectModel m, Data d) {
        d.grill = m.cubeGrillOn;
        if (!d.grill) return;
        double hw = d.W / 2.0;
        double hh = d.H / 2.0;
        double pw = GRILL_POST;
        d.grillPost = Math.max(25.0, Math.min(200.0, m.cubeGrillPostCm));
        double gh = Math.max(grillMinCm(), Math.min(grillMaxCm(d.grillPost), m.cubeGrillHeightCm));
        d.grillRods = Math.max(2, Math.min(60, m.cubeGrillRods));
        // Parrilla: por dentro de la cara de adentro del marco de arriba (0.5 cm de holgura por lado).
        d.grillW = Math.max(10.0, d.W - 2.0 * d.fd - 1.0);
        d.grillD = Math.max(10.0, d.D - 2.0 * d.fd - 1.0);
        double gw = d.grillW / 2.0;
        double gd = d.grillD / 2.0;
        double y0 = hh + gh;
        d.grillY = y0;
        double f = GRILL_FRAME;
        // PTR de 1" que suben por fuera de los lados, al centro del fondo, soldados al marco de arriba.
        for (int s = -1; s <= 1; s += 2) {
            d.parts.add(box(K_GRILL_POST, 'y', s * hw, s * (hw + pw), hh - d.fc, hh + d.grillPost, -pw / 2.0, pw / 2.0));
            d.grillPostCuts.add(d.grillPost + d.fc);
        }
        // Marco de la parrilla (1/2") y varillas (1/4") de frente a atras.
        d.parts.add(box(K_GRILL, 'x', -gw, gw, y0, y0 + f, gd - f, gd));
        d.parts.add(box(K_GRILL, 'x', -gw, gw, y0, y0 + f, -gd, -gd + f));
        d.parts.add(box(K_GRILL, 'z', -gw, -gw + f, y0, y0 + f, -gd, gd));
        d.parts.add(box(K_GRILL, 'z', gw - f, gw, y0, y0 + f, -gd, gd));
        int n = d.grillRods;
        for (int i = 0; i < n; i++) {
            double xc = -gw + f + (i + 1) * (2.0 * gw - 2.0 * f) / (n + 1);
            d.parts.add(box(K_GRILL, 'z', xc - GRILL_ROD / 2.0, xc + GRILL_ROD / 2.0, y0 + f - GRILL_ROD, y0 + f,
                    -gd + f, gd - f));
        }
        // Guias en C (1 1/4", 10 cm, paradas): espalda pegada por dentro, alas por adelante y por detras del PTR.
        double yc = y0 + f / 2.0;
        double t = 0.3;
        for (int s = -1; s <= 1; s += 2) {
            double web0 = s * (hw - t - 0.05);
            double web1 = s * (hw - 0.05);
            double far = s * (hw - t - 0.05 + GRILL_C);
            d.parts.add(box(K_GUIDE, 'y', web0, web1, yc - GRILL_C_LEN / 2.0, yc + GRILL_C_LEN / 2.0,
                    -pw / 2.0 - t - 0.05, pw / 2.0 + t + 0.05));
            for (int sz = -1; sz <= 1; sz += 2) {
                d.parts.add(box(K_GUIDE, 'y', web0, far, yc - GRILL_C_LEN / 2.0, yc + GRILL_C_LEN / 2.0,
                        sz * (pw / 2.0 + 0.05), sz * (pw / 2.0 + 0.05 + t)));
            }
            // Union de la orilla de la parrilla a la espalda de la guia (varilla de 1/2").
            d.parts.add(box(K_GRILL, 'x', s * gw, web0, y0, y0 + f, -f / 2.0, f / 2.0));
        }
        // Barra larga que atraviesa los PTR arriba y manivela sencilla del lado derecho.
        d.barY = hh + d.grillPost - 4.0;
        double r = GRILL_BAR_R;
        double xEnd = hw + pw + 3.0;
        d.grillCyl.add(new double[]{'x', d.barY, 0.0, r, -xEnd, xEnd});
        d.grillCyl.add(new double[]{'y', xEnd, 0.0, r, d.barY - 14.0, d.barY});
        d.grillCyl.add(new double[]{'x', d.barY - 14.0, 0.0, r, xEnd, xEnd + 8.0});
        d.grillCyl.add(new double[]{'x', d.barY - 14.0, 0.0, r * 1.6, xEnd + 2.5, xEnd + 8.0});
        // Cadenas: de la barra bajan y se abren en Y invertida a las dos esquinas de su lado.
        for (int s = -1; s <= 1; s += 2) {
            double xs = s * (gw - 3.0);
            double[] top = {xs, d.barY - r, 0.0};
            double jy = y0 + f + 0.4 * (d.barY - r - (y0 + f));
            double[] junction = {xs, jy, 0.0};
            addChain(d, top, junction);
            for (int sz = -1; sz <= 1; sz += 2) {
                addChain(d, junction, new double[]{s * (gw - 1.0), y0 + f, sz * (gd - 1.0)});
            }
        }
    }

    /** Eslabones de cadena de p a q (alternados a 90° como una cadena real). */
    private static void addChain(Data d, double[] p, double[] q) {
        double dx = q[0] - p[0], dy = q[1] - p[1], dz = q[2] - p[2];
        double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 0.5) return;
        double[] u = {dx / l, dy / l, dz / l};
        double[] ref = Math.abs(u[2]) < 0.9 ? new double[]{0, 0, 1} : new double[]{1, 0, 0};
        double[] a1 = norm(cross(u, ref));
        double[] a2 = norm(cross(u, a1));
        double step = 1.2;
        int k = 0;
        for (double s = 0.0; s < l - 0.2; s += step, k++) {
            double e = Math.min(l, s + 1.4);
            Bar b = new Bar();
            b.a = new double[]{p[0] + u[0] * s, p[1] + u[1] * s, p[2] + u[2] * s};
            b.b = new double[]{p[0] + u[0] * e, p[1] + u[1] * e, p[2] + u[2] * e};
            b.across = (k % 2 == 0) ? a1 : a2;
            b.nrm = (k % 2 == 0) ? a2 : a1;
            b.face = 0.8;
            b.depth = 0.22;
            d.chain.add(b);
        }
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static double[] norm(double[] v) {
        double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (l < 1e-9) return new double[]{1, 0, 0};
        return new double[]{v[0] / l, v[1] / l, v[2] / l};
    }

    private static void addGrillRows(ProjectModel m, Data d) {
        double gw = d.grillW;
        double gd = d.grillD;
        double f = GRILL_FRAME;
        double hw = d.W / 2.0;
        double arm = Math.max(0.5, (hw - 0.35) - gw / 2.0);
        double bar = 2.0 * (hw + GRILL_POST + 3.0);
        String[][] rows = {
                {"PR1", "PTR 1\"", "2", fmt(d.grillPost + d.fc),
                        "Parrilla: PTR que sube por fuera del cubo, al centro del fondo | 90° (0° tronz.) | Soldado al marco de arriba"},
                {"PR2", "Barra redonda 5/8\"", "1", fmt(bar),
                        "Parrilla: barra de la manivela que atraviesa los dos PTR (representación)"},
                {"PR3", "Varilla cuadrada 1/2\"", "2", fmt(gw),
                        "Parrilla: marco, frente y atrás | 45° (45° tronz.) en las dos puntas (inglete)"},
                {"PR4", "Varilla cuadrada 1/2\"", "2", fmt(gd),
                        "Parrilla: marco, lados | 45° (45° tronz.) en las dos puntas (inglete)"},
                {"PR5", "Varilla cuadrada 1/4\"", String.valueOf(d.grillRods), fmt(gd - 2.0 * f),
                        "Parrilla: varillas de frente a atrás | 90° (0° tronz.) | Repartidas parejo"},
                {"PR6", "PTR en C 1 1/4\"", "2", fmt(GRILL_C_LEN),
                        "Parrilla: guía parada, la espalda pegada a la parrilla por dentro y las alas abrazan el PTR de 1\""},
                {"PR7", "Varilla cuadrada 1/2\"", "2", fmt(arm),
                        "Parrilla: unión de la orilla de la parrilla a la espalda de la guía | 90° (0° tronz.)"},
        };
        int k = 1;
        for (String[] r : rows) {
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Parrilla", r[1], Integer.parseInt(r[2]),
                    Double.parseDouble(r[3]), r[4], 0, 0, 0, 0);
            p.label = r[0];
            p.number = k++;
            m.cutList.add(p);
        }
        // Piezas compradas: solo su cantidad (sin medidas).
        ProjectModel.CutPiece ch = new ProjectModel.CutPiece("Aditam.", "Cadena", 2, 0.0,
                "Parrilla: cadena de la barra en Y invertida a las dos esquinas de cada lado | Pieza comprada", 0, 0, 0, 0);
        ch.label = "AP1";
        m.cutList.add(ch);
        ProjectModel.CutPiece mv = new ProjectModel.CutPiece("Aditam.", "Manivela", 1, 0.0,
                "Parrilla: manivela sencilla doblada, del lado derecho | Pieza comprada o hecha", 0, 0, 0, 0);
        mv.label = "AP2";
        m.cutList.add(mv);
    }

    private static String fmt(double v) {
        return String.format(Locale.US, "%.4f", v);
    }
}
