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
 *  - Parrilla elevadiza con manivela (opcional, apagada por defecto): dos PTR de 1" que suben del marco de arriba
 *    (lados izquierdo y derecho, al centro del fondo), barra larga arriba que termina en una manivela del lado derecho,
 *    parrilla de varilla cuadrada (marco de 1/2" y varillas de 1/4") que cabe por dentro de la cara interna del marco,
 *    cadena en Y invertida en cada lado y una guia de PTR en C de 1 1/4" (10 cm) en cada lado que corre sobre el PTR.
 *  - Vistas para los PDF y el editor de cotas: cara delantera (la puerta) y cara trasera (vista desde atras).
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
    /** Parrilla: PTR de 1" que sube, marco y varillas de la parrilla, y guias en C. */
    static final int K_GRILL_POST = 6;
    static final int K_GRILL_FRAME = 7;
    static final int K_GRILL_ROD = 8;
    static final int K_GRILL_GUIDE = 9;

    /** Parrilla: PTR de 1", varilla cuadrada de 1/2" (marco) y de 1/4" (varillas), guia en C de 1 1/4" de 10 cm. */
    static final double GRILL_POST_CM = 2.54;
    static final double GRILL_FRAME_CM = 1.27;
    static final double GRILL_ROD_CM = 0.635;
    static final double GUIDE_W_CM = 3.175;
    static final double GUIDE_H_CM = 10.0;
    static final double GUIDE_T_CM = 0.2;
    /** Holgura de la parrilla contra la cara interna del marco (frente y atras). */
    static final double GRILL_CLEAR_CM = 0.5;
    /** Barra larga de arriba (redonda lisa 5/8") y manivela. */
    static final double GRILL_BAR_D_CM = 1.5875;
    static final double CRANK_DROP_CM = 12.0;
    static final double CRANK_HANDLE_CM = 10.0;
    /** Pasos de los botones: altura de la parrilla de 2 en 2 cm y largo de los PTR de 5 en 5 cm. */
    static final double GRILL_STEP_CM = 2.0;
    static final double GRILL_POST_STEP_CM = 5.0;
    static final double GRILL_POST_MAX_CM = 250.0;

    /** Caras donde se dibuja: 0 = puerta, 1 = lado izquierdo, 2 = lado derecho, 3 = atras, 4 = abajo. */
    static final String[] PANEL_NAMES = {"puerta", "lado izquierdo", "lado derecho", "parte de atrás", "parte de abajo"};

    /** Caras de los PDF y del editor de cotas. */
    static final int FACE_FRONT = 0;
    static final int FACE_SIDE = 1;
    static final int FACE_BACK = 2;
    static final int FACE_TOP = 3;
    static final String[] FACE_NAMES = {"CARA DELANTERA", "CARA LATERAL", "CARA TRASERA", "CARA AÉREA"};
    static final String[] FACE_NOTES = {"(puerta)", "(lado derecho, visto desde la derecha)", "(vista desde atrás)",
            "(vista desde arriba, el frente abajo)"};

    /** Pincel en las patas: cara del grupo (CustomStroke.cubeFace) = una solera alrededor de las patas. */
    static final int STROKE_SKIRT = 2;

    /** Pieza alineada con los ejes (caja), para la vista 3D. */
    static final class Part {
        double x0, x1, y0, y1, z0, z1;
        int kind;
        boolean round;
        /** Eje a lo largo de la pieza ('x', 'y' o 'z'). */
        char axis;
        /** Soleras de las patas: grupo del pincel y numero de vuelta (para borrar con "Borrar"). */
        int stroke = -1;
        int member = -1;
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
        /** Contorno con el corte ideal en coordenadas de la cara (null = punta recta). */
        double[][] contour;
        Panel pn;
    }

    /** Parrilla elevadiza (medidas en cm; x = distancia al centro en cada lado). */
    static final class Grill {
        /** PTR de 1": cara de adentro y de afuera (|x|), de abajo a arriba (y) y su largo. */
        double postIn, postOut, postY0, postY1, postLen;
        /** Guia en C: cara de afuera de la espalda (|x|, es la orilla de la parrilla) y punta de las alas (|x|). */
        double guideBack, guideTip;
        /** Parrilla: ancho, fondo, parte de abajo (y) y altura sobre el cubo (de la cara de arriba del marco). */
        double gw, gd, y0, height, minHeight, maxHeight;
        /** Varillas: cantidad, luz libre entre ellas y su largo. */
        int bars;
        int maxBars;
        double barGap, rodLen;
        /** Barra larga: altura del eje y puntas (x); la manivela sale de la punta derecha. */
        double barY, barX0, barX1;
        /** Cadenas: 2 por lado (de la barra a la Y, y de la Y a las dos esquinas). Cada una: {x, y, z} por punto. */
        final List<double[][]> chains = new ArrayList<>();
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
        /** Piezas del interior agrupadas por largo, cortes y material (para la lista). */
        final Map<String, ProjectModel.CutPiece> innerRows = new LinkedHashMap<>();
        String info = "";
        /** Parrilla elevadiza (null = no lleva). */
        Grill grill;
        /**
         * Vistas para los PDF y el editor de cotas (ver FACE_*): cara delantera (la de siempre), cara lateral (lado
         * derecho visto desde la derecha), cara trasera (vista desde atras) y cara aerea (desde arriba, frente abajo).
         */
        List<ProjectModel.CutPiece> frontOuter, frontInner;
        final List<ProjectModel.CutPiece> sideOuter = new ArrayList<>();
        final List<ProjectModel.CutPiece> sideInner = new ArrayList<>();
        final List<ProjectModel.CutPiece> backOuter = new ArrayList<>();
        final List<ProjectModel.CutPiece> backInner = new ArrayList<>();
        final List<ProjectModel.CutPiece> topOuter = new ArrayList<>();
        final List<ProjectModel.CutPiece> topInner = new ArrayList<>();
        /** Hueco de cada cara para las cotas {minX, minY, maxX, maxY}. */
        double[] frontWall, sideWall, backWall, topWall;
        /** Interior: piezas de la puerta, del lado derecho y de la cara de atras (para las vistas). */
        final List<ProjectModel.CutPiece> doorPieces = new ArrayList<>();
        final List<ProjectModel.CutPiece> sidePieces = new ArrayList<>();
        final List<ProjectModel.CutPiece> backPieces = new ArrayList<>();
        /** Soleras de las patas: alto de cada vuelta (de su orilla de abajo al piso). */
        final List<Double> skirtFloors = new ArrayList<>();
        final Map<String, String> rowLabel = new LinkedHashMap<>();
        /** Numero de cada pieza de la puerta en la lista: travesaño, vertical, horizontal y vertical de la puerta. */
        String headLbl = "", jambLbl = "", doorHLbl = "", doorVLbl = "";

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
            convertLegacySkirt(m);
            double floor = d.floorY();
            double t = d.skirtT;
            double top = d.leg - 0.5 - d.skirtW;
            // Cada grupo dibujado con el pincel en las patas = soleras que rodean las 4 patas (por fuera), la de abajo a
            // la distancia del piso del grupo y las demas repartidas parejo hacia arriba.
            for (int si = 0; si < m.customStrokes.size(); si++) {
                ProjectModel.CustomStroke st = m.customStrokes.get(si);
                if (st.cubeFace != STROKE_SKIRT) continue;
                int n = Math.max(1, Math.min(10, st.copies));
                double first = Math.max(0.0, Math.min(Math.max(0.0, top), st.floorCm));
                double step = (d.leg - first) / n;
                for (int k = 0; k < n; k++) {
                    int member = k + 1;
                    if (st.skippedIndices.contains(member)) continue;
                    double hgt = first + k * step;
                    if (hgt > top + 1e-6) break;
                    double y0 = floor + hgt;
                    double y1 = y0 + d.skirtW;
                    // Por fuera de las patas: frente y atras de lado a lado (cubren las puntas de las de los lados).
                    Part[] ring = {
                            box(K_SKIRT, 'x', -hw - t, hw + t, y0, y1, hd, hd + t),
                            box(K_SKIRT, 'x', -hw - t, hw + t, y0, y1, -hd - t, -hd),
                            box(K_SKIRT, 'z', hw, hw + t, y0, y1, -hd, hd),
                            box(K_SKIRT, 'z', -hw - t, -hw, y0, y1, -hd, hd)};
                    for (Part rp : ring) {
                        rp.stroke = si;
                        rp.member = member;
                        d.parts.add(rp);
                    }
                    d.skirtFloors.add(hgt);
                    d.skirtCuts.add(d.W + 2.0 * t);
                    d.skirtCuts.add(d.W + 2.0 * t);
                    d.skirtCuts.add(d.D);
                    d.skirtCuts.add(d.D);
                }
            }
            d.skirtN = d.skirtFloors.size();
        }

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

        // ---- Parrilla elevadiza con manivela (opcional) ----
        if (m.cubeGrillOn) buildGrill(m, d);

        // La chapa de la puerta (y su base) se acomoda antes del interior: las piezas de la puerta que pasarian por
        // detras de la base se parten o se acortan para topar con ella.
        m.cubeData = d;
        Hardware.compute(m);

        List<ProjectModel.CutPiece> doorPieces = buildInfill(m, d);
        int act = m.activeStrokeIndex;
        if (act >= 0 && act < m.customStrokes.size() && m.customStrokes.get(act).cubeFace == STROKE_SKIRT) {
            // Cuantas soleras caben en las patas desde la de abajo (con al menos 1 cm entre una y otra).
            double first = Math.max(0.0, m.customStrokes.get(act).floorCm);
            int fit = d.leg <= 0.0 ? 1 : (int) Math.floor((d.leg - first) / Math.max(0.5, d.skirtW + 1.0));
            m.maxAllowedCopiesForActiveStroke = Math.max(1, Math.min(10, fit));
        }

        addCutRows(m, d);
        buildFrontView(m, d, doorPieces);
        buildSideView(m, d);
        buildBackView(m, d);
        buildTopView(m, d);

        StringBuilder info = new StringBuilder();
        info.append(String.format(Locale.US, "Cubo %s x %s x %s (ancho x alto x fondo, exterior)",
                len(m, d.W), len(m, d.H), len(m, d.D)));
        if (d.leg > 0.0) {
            info.append(String.format(Locale.US, " | Patas de %s (alto total %s)", len(m, d.leg), len(m, d.H + d.leg)));
            if (d.skirtN > 0) {
                double low = Double.MAX_VALUE;
                for (double f : d.skirtFloors) low = Math.min(low, f);
                info.append(String.format(Locale.US, " | %d solera(s) alrededor de las patas, la de abajo a %s del piso",
                        d.skirtN, len(m, low)));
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
        info.append("\nLuz entre la puerta y el marco del cubo: 1/8\" (0.32 cm) por lado");
        if (d.grill != null) {
            Grill gr = d.grill;
            info.append(String.format(Locale.US,
                    "\nParrilla elevadiza: %s x %s, %d varillas (luz %s), a %s sobre el cubo | PTR de 1\" de %s",
                    len(m, gr.gw), len(m, gr.gd), gr.bars, len(m, gr.barGap), len(m, gr.height), len(m, gr.postLen)));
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
        List<ProjectModel.CutPiece> doorPieces = d.doorPieces;
        if (m.customStrokes.isEmpty()) return doorPieces;
        int[] cap = {40};
        // Base de la chapa de la puerta, en coordenadas de la cara de la puerta (centro de la puerta en y = 0).
        double[] plate = Hardware.plateRect(m.hwData);
        if (plate != null) plate = new double[]{plate[0], plate[1] - d.doorCy, plate[2], plate[3] - d.doorCy};
        for (int pi = 0; pi < d.panels.length; pi++) {
            Panel p = d.panels[pi];
            int face = pi == 0 ? 0 : 1;
            List<ProjectModel.CutPiece> segs = GeometryEngine.cubePanelPieces(m, face, p.w, p.h, cap, pi);
            if (pi == 0 && plate != null) segs = cutByPlate(m, segs, plate);
            // Corte ideal en las puntas: contra el hueco de la cara y contra las otras piezas de la misma cara.
            MiterGeometry.buildPanelContours(m, segs, p.w, p.h);
            if (pi == 0) doorPieces.addAll(segs);
            if (pi == 2) d.sidePieces.addAll(segs);
            if (pi == 3) d.backPieces.addAll(segs);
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
                b.pn = p;
                b.contour = copyPoly(s.contour2D, 0.0);
                d.bars.add(b);
                // Lista: misma clave = mismo largo, cortes y material.
                addPieceRow(d, s);
            }
        }
        m.maxAllowedCopiesForActiveStroke = Math.max(1, cap[0]);
        return doorPieces;
    }

    /**
     * Puerta del cubo: las piezas del interior que pasarian por detras de la base de la chapa se parten (verticales:
     * arriba y abajo de la base) o se acortan (horizontales: hasta la cara de la base).
     */
    private static List<ProjectModel.CutPiece> cutByPlate(ProjectModel m, List<ProjectModel.CutPiece> segs, double[] plate) {
        List<ProjectModel.CutPiece> out = new ArrayList<>();
        for (ProjectModel.CutPiece s : segs) {
            List<double[]> rest = s.solera ? null
                    : Hardware.cutByPlate(s.x1, s.y1, s.x2, s.y2, Math.max(0.25, m.faceOf(s) / 2.0), plate);
            if (rest == null) {
                out.add(s);
                continue;
            }
            double cl = Math.hypot(s.x2 - s.x1, s.y2 - s.y1);
            double tipEach = Math.max(0.0, s.lengthCm - cl) / 2.0;
            for (double[] q : rest) {
                String desc = s.cutAngles == null || s.cutAngles.isEmpty() ? Hardware.PLATE_CUT_NOTE
                        : s.cutAngles + " | " + Hardware.PLATE_CUT_NOTE;
                ProjectModel.CutPiece c = new ProjectModel.CutPiece(s.group, s.profileName, 1,
                        Math.hypot(q[2] - q[0], q[3] - q[1]) + tipEach, desc, q[0], q[1], q[2], q[3]);
                c.alt = s.alt;
                c.spec = s.spec;
                c.shortPost = s.shortPost;
                c.sourceStrokeIndex = s.sourceStrokeIndex;
                c.generatedMemberIndex = s.generatedMemberIndex;
                c.lineId = s.lineId;
                out.add(c);
            }
        }
        return out;
    }

    /** Clave del renglon de la lista: mismo material, largo y cortes. */
    private static String rowKey(ProjectModel.CutPiece s) {
        return (s.alt ? "A|" : "I|") + (s.spec != null ? s.spec.key() : s.profileName) + "|"
                + Math.round(s.lengthCm * 10.0) + "|" + s.cutAngles;
    }

    private static void addPieceRow(Data d, ProjectModel.CutPiece s) {
        String key = rowKey(s);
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
            d.jambLbl = "M" + k;
            k++;
        }
        if (d.heads) {
            double lh = d.jambs ? d.doorW + 2.0 * GAP_CM : d.openW;
            row(m, fp, 2, lh,
                    d.jambs ? "Marco de la puerta: travesaño | 90° tubo (0° tronz.) | Entre los verticales de la puerta"
                            : "Marco de la puerta: travesaño | 90° tubo (0° tronz.) | Entre postes",
                    "M" + k, k);
            d.headLbl = "M" + k;
            k++;
        }
        row(m, fp, 2, d.doorW, "Puerta: horizontal | 45° tubo (45° tronz.) en las dos puntas (inglete) | 1/8\" de luz con el marco",
                "M" + k, k);
        d.doorHLbl = "M" + k;
        k++;
        row(m, fp, 2, d.doorH, "Puerta: vertical | 45° tubo (45° tronz.) en las dos puntas (inglete) | 1/8\" de luz con el marco",
                "M" + k, k);
        d.doorVLbl = "M" + k;
        // Interior (pincel): numerado del mas corto al mas largo.
        List<Map.Entry<String, ProjectModel.CutPiece>> inner = new ArrayList<>(d.innerRows.entrySet());
        java.util.Collections.sort(inner, (a, b) -> Double.compare(a.getValue().lengthCm, b.getValue().lengthCm));
        int n = 1;
        for (Map.Entry<String, ProjectModel.CutPiece> en : inner) {
            ProjectModel.CutPiece r = en.getValue();
            r.number = n;
            r.label = String.valueOf(n);
            d.rowLabel.put(en.getKey(), r.label);
            n++;
            m.cutList.add(r);
        }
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
        if (d.grill != null) addGrillRows(m, d.grill);
    }

    /** Renglones de la parrilla elevadiza (grupo "Parrilla"). La cadena y la manivela van sin medida. */
    private static void addGrillRows(ProjectModel m, Grill g) {
        grillRow(m, "PTR 1\" x 1\"", 2, g.postLen,
                "PTR de 1\" que sube del cubo | Lados izquierdo y derecho, al centro del fondo | Parado y soldado encima del marco de arriba (al centro de su ancho) | Corte recto 90° (0° tronz.)",
                "G1", 1);
        grillRow(m, "Barra redonda lisa 5/8\"", 1, g.barX1 - g.barX0,
                "Barra larga de arriba (representación): atraviesa los dos PTR | Del lado derecho termina en la manivela",
                "G2", 2);
        grillRow(m, "Varilla cuadrada 1/2\"", 2, g.gw,
                "Marco de la parrilla: frente y atrás | 45° (45° tronz.) en las dos puntas (inglete)", "G3", 3);
        grillRow(m, "Varilla cuadrada 1/2\"", 2, g.gd,
                "Marco de la parrilla: lados | 45° (45° tronz.) en las dos puntas (inglete)", "G4", 4);
        grillRow(m, "Varilla cuadrada 1/4\"", g.bars, g.rodLen,
                String.format(Locale.US, "Varillas de la parrilla | Corte recto 90° (0° tronz.) | De lado a lado del marco de la parrilla, repartidas parejo (luz libre %s)",
                        len(m, g.barGap)), "G5", 5);
        grillRow(m, "PTR en C 1 1/4\"", 2, GUIDE_H_CM,
                "Guía de la parrilla, parada en vertical (una por lado) | La espalda de la C pegada a la orilla de la parrilla por dentro; las alas abrazan por adelante y por detrás el PTR de 1\" | Lo abierto de la C hacia afuera",
                "G6", 6);
        grillRow(m, "Cadena", 2, 0.0, "Cadena en Y invertida (un tramo por lado): de la barra a las dos esquinas de la parrilla de ese lado",
                "G7", 7);
        grillRow(m, "Manivela", 1, 0.0, "Manivela sencilla doblada, en la punta derecha de la barra larga", "G8", 8);
    }

    private static void grillRow(ProjectModel m, String profile, int qty, double len, String desc, String label, int number) {
        ProjectModel.CutPiece p = new ProjectModel.CutPiece("Parrilla", profile, qty, len, desc, 0, 0, 0, 0);
        p.label = label;
        p.number = number;
        m.cutList.add(p);
    }

    /**
     * Parrilla elevadiza: PTR de 1" parados encima del marco de arriba (lados izquierdo y derecho, al centro
     * del fondo), guias en C que corren sobre ellos, parrilla por dentro de la cara interna del marco, barra larga con
     * manivela y cadenas en Y invertida.
     */
    private static void buildGrill(ProjectModel m, Data d) {
        double hw = d.W / 2.0;
        double hh = d.H / 2.0;
        double hd = d.D / 2.0;
        Grill g = new Grill();
        double inX = hw - d.fd;                         // cara interna de los lados del marco de arriba
        double inZ = hd - Math.max(d.fd, d.pd);         // cara interna del frente y de atras
        // PTR de 1" ENCIMA del marco de arriba: parado sobre la cara de arriba de los lados, al centro de su ancho.
        double railMid = hw - d.fd / 2.0;
        g.postOut = railMid + GRILL_POST_CM / 2.0;
        g.postIn = railMid - GRILL_POST_CM / 2.0;
        // Guia en C: la espalda junto al PTR (con holgura) y pegada a la orilla de la parrilla, que no pasa de la cara
        // interna del marco; las alas abrazan el PTR por adelante y por detras, lo abierto hacia afuera.
        g.guideBack = Math.min(inX, g.postIn - GUIDE_T_CM - 0.3);
        g.guideTip = g.guideBack + GUIDE_W_CM;
        g.gw = 2.0 * g.guideBack;
        g.gd = 2.0 * (inZ - GRILL_CLEAR_CM);
        if (g.gw < 10.0 || g.gd < 10.0) return; // el cubo es demasiado chico para la parrilla
        double minPost = GUIDE_H_CM + 12.0;
        g.postLen = Math.max(minPost, Math.min(GRILL_POST_MAX_CM, m.cubeGrillPostCm));
        g.postY0 = hh;
        g.postY1 = g.postY0 + g.postLen;
        g.barY = g.postY1 - 3.0;
        g.barX0 = -g.postOut - 3.0;
        g.barX1 = g.postOut + 4.0;
        g.minHeight = 0.0;
        g.maxHeight = Math.max(0.0, g.barY - GRILL_BAR_D_CM / 2.0 - 6.0 - GUIDE_H_CM - hh);
        g.height = Math.max(g.minHeight, Math.min(g.maxHeight, m.cubeGrillHeightCm));
        g.y0 = hh + g.height;
        double f = GRILL_FRAME_CM;
        double gdIn = g.gd - 2.0 * f;
        g.maxBars = Math.max(1, (int) Math.floor((gdIn - 1.0) / (GRILL_ROD_CM + 1.0)));
        g.bars = Math.max(1, Math.min(g.maxBars, m.cubeGrillBars));
        g.barGap = (gdIn - g.bars * GRILL_ROD_CM) / (g.bars + 1.0);
        g.rodLen = g.gw - 2.0 * f;

        // PTR de 1" que suben (parados y soldados encima del marco de arriba).
        for (int s = -1; s <= 1; s += 2) {
            d.parts.add(box(K_GRILL_POST, 'y', s * g.postIn, s * g.postOut, g.postY0, g.postY1,
                    -GRILL_POST_CM / 2.0, GRILL_POST_CM / 2.0));
        }
        // Marco de la parrilla (varilla cuadrada de 1/2") y varillas de 1/4" (de lado a lado, repartidas parejo).
        double y0 = g.y0;
        double hx = g.gw / 2.0;
        double hz = g.gd / 2.0;
        for (int s = -1; s <= 1; s += 2) {
            d.parts.add(box(K_GRILL_FRAME, 'x', -hx, hx, y0, y0 + f, s * hz, s * (hz - f)));
            d.parts.add(box(K_GRILL_FRAME, 'z', s * hx, s * (hx - f), y0, y0 + f, -hz + f, hz - f));
        }
        for (int i = 0; i < g.bars; i++) {
            double zc = -gdIn / 2.0 + g.barGap * (i + 1) + GRILL_ROD_CM * (i + 0.5);
            d.parts.add(box(K_GRILL_ROD, 'x', -hx + f, hx - f, y0 + f - GRILL_ROD_CM, y0 + f,
                    zc - GRILL_ROD_CM / 2.0, zc + GRILL_ROD_CM / 2.0));
        }
        // Guias en C: espalda pegada a la orilla de la parrilla, alas abrazando el PTR por adelante y por detras,
        // lo abierto hacia afuera.
        double t = GUIDE_T_CM;
        double gz = GUIDE_W_CM / 2.0;
        for (int s = -1; s <= 1; s += 2) {
            double xb = s * g.guideBack;
            d.parts.add(box(K_GRILL_GUIDE, 'y', xb, xb + s * t, y0, y0 + GUIDE_H_CM, -gz, gz));
            d.parts.add(box(K_GRILL_GUIDE, 'y', xb, s * g.guideTip, y0, y0 + GUIDE_H_CM, gz - t, gz));
            d.parts.add(box(K_GRILL_GUIDE, 'y', xb, s * g.guideTip, y0, y0 + GUIDE_H_CM, -gz, -gz + t));
        }
        // Cadenas en Y invertida: de la barra baja a la Y y se abre a las dos esquinas de la parrilla de ese lado.
        double top = g.barY - GRILL_BAR_D_CM / 2.0;
        double yTopG = y0 + f;
        for (int s = -1; s <= 1; s += 2) {
            double xc = s * (g.guideBack - 1.2);
            double yj = Math.min(yTopG + 0.45 * hz, top - 3.0);
            if (yj < yTopG + 2.0) yj = (top + yTopG) / 2.0;
            double xe = s * (hx - f / 2.0);
            double ze = hz - f / 2.0;
            g.chains.add(new double[][]{{xc, top, 0.0}, {xc, yj, 0.0}});
            g.chains.add(new double[][]{{xc, yj, 0.0}, {xe, yTopG, ze}});
            g.chains.add(new double[][]{{xc, yj, 0.0}, {xe, yTopG, -ze}});
        }
        d.grill = g;
    }

    private static double[][] rect(double x0, double y0, double x1, double y1) {
        double ax = Math.min(x0, x1), bx = Math.max(x0, x1);
        double ay = Math.min(y0, y1), by = Math.max(y0, y1);
        return new double[][]{{ax, ay}, {bx, ay}, {bx, by}, {ax, by}};
    }

    private static ProjectModel.CutPiece viewPiece(String group, String profile, double len, String desc,
                                                   double x0, double y0, double x1, double y1, String label, int number) {
        boolean vert = Math.abs(y1 - y0) >= Math.abs(x1 - x0);
        double cx = (x0 + x1) / 2.0;
        double cy = (y0 + y1) / 2.0;
        ProjectModel.CutPiece p = new ProjectModel.CutPiece(group, profile, 1, len, desc,
                vert ? cx : Math.min(x0, x1), vert ? Math.min(y0, y1) : cy,
                vert ? cx : Math.max(x0, x1), vert ? Math.max(y0, y1) : cy);
        p.contour2D = rect(x0, y0, x1, y1);
        p.label = label == null ? "" : label;
        p.number = number;
        return p;
    }

    private static int numOf(String label) {
        if (label == null) return 0;
        String dg = label.replaceAll("[^0-9]", "");
        if (dg.isEmpty()) return 0;
        try {
            return Integer.parseInt(dg);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Parrilla vista de frente (sx = 1) o desde atras (sx = -1, x al reves): PTR, guias, la parrilla de canto, barra,
     * manivela y cadenas. Van primero en la lista del marco para que el marco del cubo se dibuje encima.
     */
    private static void addGrillView(ProjectModel m, Data d, List<ProjectModel.CutPiece> out, double sx) {
        Grill g = d.grill;
        if (g == null) return;
        int dark = 0xFF64748B;
        int steel = 0xFF94A3B8;
        int chain = 0xFF475569;
        List<ProjectModel.CutPiece> l = new ArrayList<>();
        for (int s = -1; s <= 1; s += 2) {
            ProjectModel.CutPiece p = viewPiece("Marco", "PTR 1\" x 1\"", g.postLen, "PTR de la parrilla",
                    sx * s * g.postIn, g.postY0, sx * s * g.postOut, g.postY1, s < 0 ? "G1" : "", s < 0 ? 1 : 0);
            p.drawColor = dark;
            l.add(p);
        }
        // Cadenas (de frente se ve la de la barra a la Y y la de la Y a la esquina).
        for (double[][] ch : g.chains) {
            double ax = sx * ch[0][0], ay = ch[0][1];
            double bx = sx * ch[1][0], by = ch[1][1];
            double dx = bx - ax, dy = by - ay;
            double ln = Math.hypot(dx, dy);
            if (ln < 0.2) continue;
            double nx = -dy / ln * 0.4, ny = dx / ln * 0.4;
            ProjectModel.CutPiece c = new ProjectModel.CutPiece("Marco", "Cadena", 1, 0.0, "Cadena", ax, ay, bx, by);
            c.contour2D = new double[][]{{ax + nx, ay + ny}, {bx + nx, by + ny}, {bx - nx, by - ny}, {ax - nx, ay - ny}};
            c.drawColor = chain;
            l.add(c);
        }
        for (int s = -1; s <= 1; s += 2) {
            ProjectModel.CutPiece p = viewPiece("Marco", "PTR en C 1 1/4\"", GUIDE_H_CM, "Guía en C",
                    sx * s * g.guideBack, g.y0, sx * s * g.guideTip, g.y0 + GUIDE_H_CM, s > 0 ? "G6" : "", s > 0 ? 6 : 0);
            p.drawColor = steel;
            l.add(p);
        }
        ProjectModel.CutPiece gr = viewPiece("Marco", "Varilla cuadrada 1/2\"", g.gw, "Parrilla",
                -g.gw / 2.0, g.y0, g.gw / 2.0, g.y0 + GRILL_FRAME_CM, "G3", 3);
        gr.drawColor = steel;
        l.add(gr);
        double r = GRILL_BAR_D_CM / 2.0;
        ProjectModel.CutPiece bar = viewPiece("Marco", "Barra redonda lisa 5/8\"", g.barX1 - g.barX0, "Barra",
                sx * g.barX0, g.barY - r, sx * g.barX1, g.barY + r, "G2", 2);
        bar.drawColor = dark;
        l.add(bar);
        ProjectModel.CutPiece cv = viewPiece("Marco", "Manivela", 0.0, "Manivela",
                sx * (g.barX1 - r), g.barY - CRANK_DROP_CM, sx * (g.barX1 + r), g.barY + r, "G8", 8);
        cv.drawColor = dark;
        l.add(cv);
        ProjectModel.CutPiece chh = viewPiece("Marco", "Manivela", 0.0, "Manivela",
                sx * g.barX1, g.barY - CRANK_DROP_CM - r, sx * (g.barX1 + CRANK_HANDLE_CM), g.barY - CRANK_DROP_CM + r, "", 0);
        chh.drawColor = dark;
        l.add(chh);
        for (ProjectModel.CutPiece p : l) p.noGap = true;
        out.addAll(0, l);
    }

    /** Copia de un contorno, movido dy en y (null si no hay). */
    static double[][] copyPoly(double[][] poly, double dy) {
        if (poly == null) return null;
        double[][] out = new double[poly.length][];
        for (int i = 0; i < poly.length; i++) out[i] = new double[]{poly[i][0], poly[i][1] + dy};
        return out;
    }

    /** Copia de una pieza del interior para una vista (con su numero de la lista y su corte ideal). */
    private static ProjectModel.CutPiece viewCopy(Data d, ProjectModel.CutPiece s, double dy) {
        String lb = d.rowLabel.get(rowKey(s));
        ProjectModel.CutPiece c = new ProjectModel.CutPiece(s.group, s.profileName, 1, s.lengthCm, s.cutAngles,
                s.x1, s.y1 + dy, s.x2, s.y2 + dy);
        c.alt = s.alt;
        c.spec = s.spec;
        c.solera = s.solera;
        c.shortPost = s.shortPost;
        c.lineId = s.lineId;
        c.sourceStrokeIndex = s.sourceStrokeIndex;
        c.generatedMemberIndex = s.generatedMemberIndex;
        c.contour2D = copyPoly(s.contour2D, dy);
        c.label = lb == null ? "" : lb;
        c.number = numOf(lb);
        return c;
    }

    /**
     * Postes, patas, soleras de las patas y marcos de arriba y abajo vistos de frente o de atras (half = medio ancho W,
     * poste pf, marcos M1) o de lado (half = medio fondo D, poste pd, marcos M2).
     */
    private static void addBodyView(ProjectModel m, Data d, List<ProjectModel.CutPiece> out, boolean side) {
        double half = side ? d.D / 2.0 : d.W / 2.0;
        double post = side ? d.pd : d.pf;
        double hh = d.H / 2.0;
        String railLbl = side ? "M2" : "M1";
        int railNum = side ? 2 : 1;
        for (int s = -1; s <= 1; s += 2) {
            double xa = s * half;
            double xb = s * (half - post);
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Marco", m.postSpec().profileName, 1, d.H - 2.0 * d.fc,
                    "Poste", (xa + xb) / 2.0, -hh + d.fc, (xa + xb) / 2.0, hh - d.fc);
            p.contour2D = rect(xa, -hh + d.fc, xb, hh - d.fc);
            p.label = "P1";
            p.number = 1;
            out.add(p);
            if (d.leg > 0.0) {
                ProjectModel.CutPiece lg = new ProjectModel.CutPiece("Marco", m.postSpec().profileName, 1, d.leg,
                        "Pata", (xa + xb) / 2.0, -hh - d.leg, (xa + xb) / 2.0, -hh);
                lg.contour2D = rect(xa, -hh - d.leg, xb, -hh);
                lg.label = "P2";
                lg.number = 2;
                // Las patas no cuentan en la medida exterior del marco (van en la altura total).
                lg.noGap = true;
                out.add(lg);
            }
        }
        // Soleras alrededor de las patas (por fuera): de frente / atras se ve S1, de lado S2 (con las puntas de S1).
        double t = d.skirtT;
        double floor = d.floorY();
        boolean first = true;
        for (double f : d.skirtFloors) {
            double y0 = floor + f;
            ProjectModel.CutPiece sk = new ProjectModel.CutPiece("Solera patas", m.cubeSkirtProfileName, 1,
                    side ? d.D : d.W + 2.0 * t, "Solera de las patas", -half - t, y0 + d.skirtW / 2.0, half + t,
                    y0 + d.skirtW / 2.0);
            sk.contour2D = rect(-half - t, y0, half + t, y0 + d.skirtW);
            sk.label = first ? (side ? "S2" : "S1") : "";
            sk.number = first ? (side ? 2 : 1) : 0;
            sk.noGap = true;
            sk.drawColor = 0xFFB8C2CC;
            out.add(sk);
            first = false;
        }
        for (int s = -1; s <= 1; s += 2) {
            double ya = s * hh;
            double yb = s * (hh - d.fc);
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, 2.0 * half,
                    "Marco", -half, (ya + yb) / 2.0, half, (ya + yb) / 2.0);
            // Visto de frente (o de lado) el marco de arriba / abajo es un rectangulo completo (el inglete esta en la
            // esquina, en el plano de arriba; no se ve de frente).
            p.contour2D = rect(-half, ya, half, yb);
            p.label = railLbl;
            p.number = railNum;
            out.add(p);
        }
    }

    /** Vista de frente (para el PDF): postes y marcos del frente como "marco"; puerta, su marco y su interior aparte. */
    private static void buildFrontView(ProjectModel m, Data d, List<ProjectModel.CutPiece> doorPieces) {
        addBodyView(m, d, m.outerSegments, false);
        addGrillView(m, d, m.outerSegments, 1.0);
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
            String lbl;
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
                // Un numero por tipo de pieza (el de abajo y el de la izquierda).
                lbl = (!vert && bottom) ? d.doorHLbl : (left ? d.doorVLbl : "");
            } else {
                p.contour2D = rect(pt.x0, pt.y0, pt.x1, pt.y1);
                boolean first = vert ? Math.min(pt.x0, pt.x1) < 0 : Math.min(pt.y0, pt.y1) < d.doorCy;
                lbl = first ? (vert ? d.jambLbl : d.headLbl) : "";
            }
            p.widthCm = d.fc;
            p.noGap = true;
            p.drawColor = 0xFFCBD5E1;
            p.label = lbl;
            p.number = numOf(lbl);
            m.innerSegments.add(p);
        }
        // Interior de la puerta (pincel), en su lugar de la vista de frente y con su corte ideal en las puntas.
        for (ProjectModel.CutPiece s : doorPieces) m.innerSegments.add(viewCopy(d, s, d.doorCy));
        double hx = d.doorW / 2.0 - d.fc;
        double hy = d.doorH / 2.0 - d.fc;
        d.frontWall = new double[]{-hx, d.doorCy - hy, hx, d.doorCy + hy};
        d.frontOuter = m.outerSegments;
        d.frontInner = m.innerSegments;
        m.cubeWall = d.frontWall;
        m.cubeViewFace = FACE_FRONT;
    }

    /** Cara lateral: el lado derecho visto desde la derecha (el frente queda a la izquierda). */
    private static void buildSideView(ProjectModel m, Data d) {
        d.sideOuter.clear();
        d.sideInner.clear();
        addBodyView(m, d, d.sideOuter, true);
        addGrillSideView(m, d, d.sideOuter);
        for (ProjectModel.CutPiece s : d.sidePieces) d.sideInner.add(viewCopy(d, s, 0.0));
        double hx = (d.D - 2.0 * d.pd) / 2.0;
        d.sideWall = new double[]{-hx, -d.openH / 2.0, hx, d.openH / 2.0};
    }

    /** Vista de la cara de atras, como se ve parado detras del cubo: postes, marcos, interior y parrilla. */
    private static void buildBackView(ProjectModel m, Data d) {
        d.backOuter.clear();
        d.backInner.clear();
        addBodyView(m, d, d.backOuter, false);
        addGrillView(m, d, d.backOuter, -1.0);
        for (ProjectModel.CutPiece s : d.backPieces) d.backInner.add(viewCopy(d, s, 0.0));
        d.backWall = new double[]{-d.openW / 2.0, -d.openH / 2.0, d.openW / 2.0, d.openH / 2.0};
    }

    /** Parrilla vista de lado (desde la derecha): PTR, guia, la parrilla de canto, barra de punta y cadena en Y. */
    private static void addGrillSideView(ProjectModel m, Data d, List<ProjectModel.CutPiece> out) {
        Grill g = d.grill;
        if (g == null) return;
        int dark = 0xFF64748B;
        int steel = 0xFF94A3B8;
        int chain = 0xFF475569;
        double r = GRILL_BAR_D_CM / 2.0;
        double hp = GRILL_POST_CM / 2.0;
        double hg = GUIDE_W_CM / 2.0;
        List<ProjectModel.CutPiece> l = new ArrayList<>();
        ProjectModel.CutPiece post = viewPiece("Marco", "PTR 1\" x 1\"", g.postLen, "PTR de la parrilla",
                -hp, g.postY0, hp, g.postY1, "G1", 1);
        post.drawColor = dark;
        l.add(post);
        // Cadena: de la barra a la Y y de la Y a las esquinas de adelante y de atras (de lado se ve la Y completa).
        for (double[][] ch : g.chains) {
            if (ch[0][0] < 0) continue; // las del lado izquierdo quedan detras
            double ax = -ch[0][2], ay = ch[0][1];
            double bx = -ch[1][2], by = ch[1][1];
            double dx = bx - ax, dy = by - ay;
            double ln = Math.hypot(dx, dy);
            if (ln < 0.2) continue;
            double nx = -dy / ln * 0.4, ny = dx / ln * 0.4;
            ProjectModel.CutPiece c = new ProjectModel.CutPiece("Marco", "Cadena", 1, 0.0, "Cadena", ax, ay, bx, by);
            c.contour2D = new double[][]{{ax + nx, ay + ny}, {bx + nx, by + ny}, {bx - nx, by - ny}, {ax - nx, ay - ny}};
            c.drawColor = chain;
            l.add(c);
        }
        ProjectModel.CutPiece gd = viewPiece("Marco", "PTR en C 1 1/4\"", GUIDE_H_CM, "Guía en C",
                -hg, g.y0, hg, g.y0 + GUIDE_H_CM, "G6", 6);
        gd.drawColor = steel;
        l.add(gd);
        ProjectModel.CutPiece gr = viewPiece("Marco", "Varilla cuadrada 1/2\"", g.gd, "Parrilla",
                -g.gd / 2.0, g.y0, g.gd / 2.0, g.y0 + GRILL_FRAME_CM, "G4", 4);
        gr.drawColor = steel;
        l.add(gr);
        // Manivela: baja junto al PTR (por fuera) y la agarradera sale hacia quien mira (se ve de punta).
        ProjectModel.CutPiece cv = viewPiece("Marco", "Manivela", 0.0, "Manivela",
                -r, g.barY - CRANK_DROP_CM, r, g.barY, "G8", 8);
        cv.drawColor = dark;
        l.add(cv);
        ProjectModel.CutPiece hd = viewPiece("Marco", "Manivela", 0.0, "Manivela",
                -r * 1.6, g.barY - CRANK_DROP_CM - r * 1.6, r * 1.6, g.barY - CRANK_DROP_CM + r * 1.6, "", 0);
        hd.drawColor = 0xFF1F2937;
        l.add(hd);
        ProjectModel.CutPiece bar = viewPiece("Marco", "Barra redonda lisa 5/8\"", 0.0, "Barra",
                -r, g.barY - r, r, g.barY + r, "G2", 2);
        bar.drawColor = dark;
        l.add(bar);
        for (ProjectModel.CutPiece p : l) p.noGap = true;
        out.addAll(0, l);
    }

    /**
     * Cara aerea (desde arriba, el frente abajo): marco de arriba con sus ingletes y, si lleva, la parrilla con sus
     * varillas, los PTR, las guias en C, la barra con la manivela y las cadenas.
     */
    private static void buildTopView(ProjectModel m, Data d) {
        d.topOuter.clear();
        d.topInner.clear();
        double hw = d.W / 2.0;
        double hd = d.D / 2.0;
        double f = d.fd;
        // Marcos de arriba vistos desde arriba: trapecios con el inglete a 45° en cada esquina (y = -z).
        double[][][] rails = {
                {{-hw, hd}, {hw, hd}, {hw - f, hd - f}, {-hw + f, hd - f}},       // atras
                {{-hw, -hd}, {-hw + f, -hd + f}, {hw - f, -hd + f}, {hw, -hd}},   // frente
                {{-hw, -hd}, {-hw, hd}, {-hw + f, hd - f}, {-hw + f, -hd + f}},   // izquierda
                {{hw, -hd}, {hw - f, -hd + f}, {hw - f, hd - f}, {hw, hd}}};      // derecha
        for (int i = 0; i < 4; i++) {
            boolean horiz = i < 2;
            double ym = horiz ? (i == 0 ? hd - f / 2.0 : -hd + f / 2.0) : 0.0;
            double xm = horiz ? 0.0 : (i == 2 ? -hw + f / 2.0 : hw - f / 2.0);
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, horiz ? d.W : d.D,
                    "Marco de arriba", horiz ? -hw : xm, horiz ? ym : -hd, horiz ? hw : xm, horiz ? ym : hd);
            p.contour2D = rails[i];
            p.label = i == 1 ? "M1" : (i == 3 ? "M2" : "");
            p.number = i == 1 ? 1 : (i == 3 ? 2 : 0);
            d.topOuter.add(p);
        }
        d.topWall = new double[]{-hw + f, -hd + f, hw - f, hd - f};
        Grill g = d.grill;
        if (g == null) return;
        int dark = 0xFF64748B;
        int steel = 0xFF94A3B8;
        int rod = 0xFFB45309;
        List<ProjectModel.CutPiece> l = new ArrayList<>();
        double fr = GRILL_FRAME_CM;
        double hx = g.gw / 2.0;
        double hz = g.gd / 2.0;
        // Marco de la parrilla (4 piezas a inglete) y varillas de lado a lado.
        double[][][] gf = {
                {{-hx, hz}, {hx, hz}, {hx - fr, hz - fr}, {-hx + fr, hz - fr}},
                {{-hx, -hz}, {-hx + fr, -hz + fr}, {hx - fr, -hz + fr}, {hx, -hz}},
                {{-hx, -hz}, {-hx, hz}, {-hx + fr, hz - fr}, {-hx + fr, -hz + fr}},
                {{hx, -hz}, {hx - fr, -hz + fr}, {hx - fr, hz - fr}, {hx, hz}}};
        for (int i = 0; i < 4; i++) {
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Marco", "Varilla cuadrada 1/2\"", 1, 0.0,
                    "Marco de la parrilla", 0, 0, 0, 0);
            p.contour2D = gf[i];
            p.drawColor = steel;
            p.label = i == 1 ? "G3" : (i == 3 ? "G4" : "");
            p.number = i == 1 ? 3 : (i == 3 ? 4 : 0);
            l.add(p);
        }
        double gdIn = g.gd - 2.0 * fr;
        for (int i = 0; i < g.bars; i++) {
            double zc = -gdIn / 2.0 + g.barGap * (i + 1) + GRILL_ROD_CM * (i + 0.5);
            ProjectModel.CutPiece p = viewPiece("Marco", "Varilla cuadrada 1/4\"", g.rodLen, "Varilla",
                    -hx + fr, -zc - GRILL_ROD_CM / 2.0, hx - fr, -zc + GRILL_ROD_CM / 2.0, i == 0 ? "G5" : "",
                    i == 0 ? 5 : 0);
            p.drawColor = rod;
            l.add(p);
        }
        // Cadenas (desde arriba: de la barra a las dos esquinas de cada lado).
        for (double[][] ch : g.chains) {
            double ax = ch[0][0], ay = -ch[0][2];
            double bx = ch[1][0], by = -ch[1][2];
            double dx = bx - ax, dy = by - ay;
            double ln = Math.hypot(dx, dy);
            if (ln < 0.2) continue;
            double nx = -dy / ln * 0.35, ny = dx / ln * 0.35;
            ProjectModel.CutPiece c = new ProjectModel.CutPiece("Marco", "Cadena", 1, 0.0, "Cadena", ax, ay, bx, by);
            c.contour2D = new double[][]{{ax + nx, ay + ny}, {bx + nx, by + ny}, {bx - nx, by - ny}, {ax - nx, ay - ny}};
            c.drawColor = 0xFF475569;
            l.add(c);
        }
        // Guias en C (espalda pegada a la parrilla, alas abrazando el PTR, abierta hacia afuera).
        double t = GUIDE_T_CM;
        double gz = GUIDE_W_CM / 2.0;
        for (int s2 = -1; s2 <= 1; s2 += 2) {
            double xb = s2 * g.guideBack;
            double xt = s2 * g.guideTip;
            double[][][] cs = {rect(xb, -gz, xb + s2 * t, gz), rect(xb, gz - t, xt, gz), rect(xb, -gz, xt, -gz + t)};
            for (int k = 0; k < 3; k++) {
                ProjectModel.CutPiece p = new ProjectModel.CutPiece("Marco", "PTR en C 1 1/4\"", 1, 0.0, "Guía en C",
                        0, 0, 0, 0);
                p.contour2D = cs[k];
                p.drawColor = steel;
                p.label = (k == 0 && s2 > 0) ? "G6" : "";
                p.number = (k == 0 && s2 > 0) ? 6 : 0;
                l.add(p);
            }
        }
        // Barra larga (al centro del fondo) con la agarradera de la manivela, y la punta de los PTR encima.
        double r = GRILL_BAR_D_CM / 2.0;
        ProjectModel.CutPiece bar = viewPiece("Marco", "Barra redonda lisa 5/8\"", g.barX1 - g.barX0, "Barra",
                g.barX0, -r, g.barX1 + CRANK_HANDLE_CM, r, "G2", 2);
        bar.drawColor = dark;
        l.add(bar);
        for (int s2 = -1; s2 <= 1; s2 += 2) {
            ProjectModel.CutPiece p = viewPiece("Marco", "PTR 1\" x 1\"", g.postLen, "PTR de la parrilla",
                    s2 * g.postIn, -GRILL_POST_CM / 2.0, s2 * g.postOut, GRILL_POST_CM / 2.0, s2 < 0 ? "G1" : "",
                    s2 < 0 ? 1 : 0);
            p.drawColor = 0xFF334155;
            l.add(p);
        }
        for (ProjectModel.CutPiece p : l) {
            p.noGap = true;
            if (p.x1 == 0.0 && p.y1 == 0.0 && p.x2 == 0.0 && p.y2 == 0.0 && p.contour2D != null) {
                // Linea de centro de la pieza (para su numero): a lo largo de su lado mas largo.
                double[] b = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
                for (double[] q : p.contour2D) {
                    b[0] = Math.min(b[0], q[0]);
                    b[1] = Math.min(b[1], q[1]);
                    b[2] = Math.max(b[2], q[0]);
                    b[3] = Math.max(b[3], q[1]);
                }
                boolean horiz = b[2] - b[0] >= b[3] - b[1];
                double mx = (b[0] + b[2]) / 2.0, my = (b[1] + b[3]) / 2.0;
                p.x1 = horiz ? b[0] : mx;
                p.y1 = horiz ? my : b[1];
                p.x2 = horiz ? b[2] : mx;
                p.y2 = horiz ? my : b[3];
            }
        }
        d.topOuter.addAll(l);
    }

    /** Version vieja (cantidad de soleras en la seccion): se pasa a un grupo del pincel en las patas. */
    private static void convertLegacySkirt(ProjectModel m) {
        if (m.cubeSkirtCount <= 0) return;
        for (ProjectModel.CustomStroke st : m.customStrokes) {
            if (st.cubeFace == STROKE_SKIRT) {
                m.cubeSkirtCount = 0;
                return;
            }
        }
        ProjectModel.CustomStroke st = new ProjectModel.CustomStroke();
        st.cubeFace = STROKE_SKIRT;
        st.copies = Math.max(1, Math.min(10, m.cubeSkirtCount));
        st.floorCm = Math.max(0.0, m.cubeSkirtFloorCm);
        st.pointsCm.add(new double[]{-1.0, 0.0});
        st.pointsCm.add(new double[]{1.0, 0.0});
        m.customStrokes.add(st);
        m.cubeSkirtCount = 0;
    }

    /** Medidas de la cara para el pincel en las patas: el alto de la orilla de abajo de una solera nueva. */
    static double skirtFloorFor(Data d, double yWorld) {
        double top = Math.max(0.0, d.leg - 0.5 - d.skirtW);
        double f = yWorld - d.floorY() - d.skirtW / 2.0;
        return Math.max(0.0, Math.min(top, Math.round(f * 2.0) / 2.0));
    }

    /**
     * Pone la cara que van a ver los PDF y el editor de cotas (FACE_FRONT, FACE_SIDE, FACE_BACK o FACE_TOP). Siempre
     * se debe regresar a la delantera al terminar (los demas calculos la usan).
     */
    static void useFace(ProjectModel m, int face) {
        Data d = m.cubeData;
        if (d == null || d.frontOuter == null) return;
        switch (face) {
            case FACE_SIDE:
                m.outerSegments = d.sideOuter;
                m.innerSegments = d.sideInner;
                m.cubeWall = d.sideWall;
                break;
            case FACE_BACK:
                m.outerSegments = d.backOuter;
                m.innerSegments = d.backInner;
                m.cubeWall = d.backWall;
                break;
            case FACE_TOP:
                m.outerSegments = d.topOuter;
                m.innerSegments = d.topInner;
                m.cubeWall = d.topWall;
                break;
            default:
                face = FACE_FRONT;
                m.outerSegments = d.frontOuter;
                m.innerSegments = d.frontInner;
                m.cubeWall = d.frontWall;
                break;
        }
        m.cubeViewFace = face;
    }
}
