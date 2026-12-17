package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Plantilla de cubo / cajon (asadores, gabinetes, cajas rectangulares) con puerta al frente.
 * Java puro (sin Android): medidas, piezas para la vista 3D, renglones de la lista de cortes y la vista de frente
 * para el PDF.
 *
 * Armado:
 *  - 4 postes verticales en las esquinas (material de los postes: tubo, PTR cuadrado o rectangular), del alto total.
 *  - Marco de arriba y marco de abajo: 4 travesaños cada uno (frente, atras y los dos lados), entre los postes, al ras
 *    por fuera (material del marco).
 *  - Puerta al frente (mismo material del marco), con 1/8" de holgura alrededor. Si la puerta llena el hueco del frente
 *    (o casi), la cara del cubo hace de marco. Si es mas chica, se genera su marco (verticales de piso a techo del hueco y
 *    travesaños de arriba y abajo entre ellos), del mismo material.
 *
 * Coordenadas: centro del cubo en (0, 0, 0); x a la derecha, y hacia arriba, z hacia el frente (el frente es z = +fondo/2).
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

    static final int K_POST = 0;
    static final int K_RAIL = 1;
    static final int K_DOOR_FRAME = 2;
    static final int K_DOOR = 3;

    /** Pieza alineada con los ejes (caja), para la vista 3D. */
    static final class Part {
        double x0, x1, y0, y1, z0, z1;
        int kind;
        boolean round;
        /** Eje a lo largo de la pieza ('x', 'y' o 'z'). */
        char axis;
        /** Puerta: punta del inglete (0 = ninguna; para dibujar la linea de 45°). */
        String label = "";
    }

    static final class Data {
        double W, H, D;
        /** Poste: a lo ancho (x) y a lo hondo (z). */
        double pf, pd;
        boolean postRound;
        /** Marco: cara (lo que se ve de frente / alto del travesaño) y fondo (hacia adentro). */
        double fc, fd;
        /** Hueco del frente entre postes y entre marcos de arriba y abajo. */
        double openW, openH;
        double doorW, doorH;
        /** Centro de la puerta (y). */
        double doorCy;
        /** true = se generan los verticales / los travesaños del marco de la puerta. */
        boolean jambs, heads;
        int pct;
        final List<Part> parts = new ArrayList<>();
        String info = "";
    }

    private static String len(ProjectModel m, double cm) {
        return LocalizationHelper.formatShortLength(cm, m.unitSystem);
    }

    /** Arma el cubo: medidas, piezas 3D, lista de cortes y vista de frente (outer / innerSegments). */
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
        d.W = Math.max(d.W, 2.0 * d.pf + 4.0);
        d.D = Math.max(d.D, 2.0 * d.pd + 4.0);
        d.H = Math.max(d.H, 2.0 * d.fc + 4.0);
        m.innerWidthCm = d.W - 2.0 * d.pf;
        m.innerHeightCm = d.H - 2.0 * d.fc;

        double hw = d.W / 2.0;
        double hh = d.H / 2.0;
        double hd = d.D / 2.0;
        d.openW = d.W - 2.0 * d.pf;
        d.openH = d.H - 2.0 * d.fc;
        double g = GAP_CM;

        // ---- Postes de las esquinas ----
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                Part p = new Part();
                p.kind = K_POST;
                p.axis = 'y';
                p.round = d.postRound;
                p.x0 = sx * hw;
                p.x1 = sx * (hw - d.pf);
                p.z0 = sz * hd;
                p.z1 = sz * (hd - d.pd);
                p.y0 = -hh;
                p.y1 = hh;
                d.parts.add(p);
            }
        }
        // ---- Marcos de arriba y de abajo (entre postes, al ras por fuera) ----
        for (int sy = -1; sy <= 1; sy += 2) {
            double ya = sy * hh;
            double yb = sy * (hh - d.fc);
            for (int sz = -1; sz <= 1; sz += 2) {
                Part p = new Part();
                p.kind = K_RAIL;
                p.axis = 'x';
                p.x0 = -hw + d.pf;
                p.x1 = hw - d.pf;
                p.y0 = ya;
                p.y1 = yb;
                p.z0 = sz * hd;
                p.z1 = sz * (hd - d.fd);
                d.parts.add(p);
            }
            for (int sx = -1; sx <= 1; sx += 2) {
                Part p = new Part();
                p.kind = K_RAIL;
                p.axis = 'z';
                p.z0 = -hd + d.pd;
                p.z1 = hd - d.pd;
                p.y0 = ya;
                p.y1 = yb;
                p.x0 = sx * hw;
                p.x1 = sx * (hw - d.fd);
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
        // Lugar que queda a cada lado de la puerta (con su holgura) para el marco de la puerta.
        double roomX = (d.openW - dw - 2.0 * g) / 2.0;
        double roomY = (d.openH - dh - 2.0 * g) / 2.0;
        d.jambs = roomX >= d.fc;
        d.heads = roomY >= d.fc;
        if (!d.jambs) dw = fullW;
        if (!d.heads) dh = fullH;
        // Una puerta no puede ser mas chica que su propio marco (dos caras y un hueco).
        dw = Math.max(dw, 2.0 * d.fc + 2.0);
        dh = Math.max(dh, 2.0 * d.fc + 2.0);
        d.doorW = dw;
        d.doorH = dh;
        d.doorCy = 0.0;
        double zf0 = hd - d.fd;
        double zf1 = hd;
        double dl = -dw / 2.0;
        double dr = dw / 2.0;
        double db = d.doorCy - dh / 2.0;
        double dt = d.doorCy + dh / 2.0;
        // Marco de la puerta.
        if (d.jambs) {
            for (int s = -1; s <= 1; s += 2) {
                Part p = new Part();
                p.kind = K_DOOR_FRAME;
                p.axis = 'y';
                double xin = s * (dw / 2.0 + g);
                p.x0 = xin;
                p.x1 = xin + s * d.fc;
                p.y0 = -hh + d.fc;
                p.y1 = hh - d.fc;
                p.z0 = zf0;
                p.z1 = zf1;
                d.parts.add(p);
            }
        }
        if (d.heads) {
            double xa = d.jambs ? -(dw / 2.0 + g) : -hw + d.pf;
            double xb = -xa;
            for (int s = -1; s <= 1; s += 2) {
                Part p = new Part();
                p.kind = K_DOOR_FRAME;
                p.axis = 'x';
                double yin = d.doorCy + s * (dh / 2.0 + g);
                p.x0 = xa;
                p.x1 = xb;
                p.y0 = yin;
                p.y1 = yin + s * d.fc;
                p.z0 = zf0;
                p.z1 = zf1;
                d.parts.add(p);
            }
        }
        // Puerta: 4 piezas a 45°.
        double[][] doorBars = {
                {dl, db, dr, db + d.fc},
                {dl, dt - d.fc, dr, dt},
                {dl, db, dl + d.fc, dt},
                {dr - d.fc, db, dr, dt}
        };
        for (int i = 0; i < 4; i++) {
            Part p = new Part();
            p.kind = K_DOOR;
            p.axis = i < 2 ? 'x' : 'y';
            p.x0 = doorBars[i][0];
            p.y0 = doorBars[i][1];
            p.x1 = doorBars[i][2];
            p.y1 = doorBars[i][3];
            p.z0 = zf0;
            p.z1 = zf1;
            d.parts.add(p);
        }

        addCutRows(m, d);
        buildFrontView(m, d);

        StringBuilder info = new StringBuilder();
        info.append(String.format(Locale.US, "Cubo %s x %s x %s (ancho x alto x fondo, exterior)",
                len(m, d.W), len(m, d.H), len(m, d.D)));
        info.append(String.format(Locale.US, "\nPuerta %d%%: %s x %s con %s de holgura", pct, len(m, d.doorW),
                len(m, d.doorH), "1/8\""));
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
        m.clearSpacingCm = 0.0;
        m.spacingAdvisory = d.info;
        m.cornerAngleSummary = "Cubo / cajón: postes a 90°, marcos de arriba y abajo a 90° entre postes, puerta a 45°";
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
        ProjectModel.CutPiece post = row(m, ps.profileName, 4, d.H,
                "Poste de esquina | Arr/Abj: 90° tubo (0° tronz.) | Alto completo del cubo", "P1", 1);
        post.anchorPost = true;
        post.spec = ps;
        int k = 1;
        row(m, fp, 4, d.W - 2.0 * d.pf,
                "Travesaño de frente y de atrás (marcos de arriba y de abajo) | 90° tubo (0° tronz.) | Entre postes",
                "M" + k, k);
        k++;
        row(m, fp, 4, d.D - 2.0 * d.pd,
                "Travesaño de los lados (marcos de arriba y de abajo) | 90° tubo (0° tronz.) | Entre postes",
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
    }

    private static double[][] rect(double x0, double y0, double x1, double y1) {
        double ax = Math.min(x0, x1), bx = Math.max(x0, x1);
        double ay = Math.min(y0, y1), by = Math.max(y0, y1);
        return new double[][]{{ax, ay}, {bx, ay}, {bx, by}, {ax, by}};
    }

    /** Vista de frente (para el PDF): postes y marcos del frente como "marco"; puerta y su marco como "interior". */
    private static void buildFrontView(ProjectModel m, Data d) {
        double hw = d.W / 2.0;
        double hh = d.H / 2.0;
        for (int s = -1; s <= 1; s += 2) {
            double xa = s * hw;
            double xb = s * (hw - d.pf);
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Marco", m.postSpec().profileName, 1, d.H, "Poste",
                    (xa + xb) / 2.0, -hh, (xa + xb) / 2.0, hh);
            p.contour2D = rect(xa, -hh, xb, hh);
            p.label = "P1";
            p.number = 1;
            m.outerSegments.add(p);
        }
        for (int s = -1; s <= 1; s += 2) {
            double ya = s * hh;
            double yb = s * (hh - d.fc);
            ProjectModel.CutPiece p = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, d.W - 2.0 * d.pf,
                    "Travesaño", -hw + d.pf, (ya + yb) / 2.0, hw - d.pf, (ya + yb) / 2.0);
            p.contour2D = rect(-hw + d.pf, ya, hw - d.pf, yb);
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
                // Inglete: el contorno de cada pieza de la puerta es un trapecio.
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
    }
}
