package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Calcula el contorno real (con cortes en ingletes) de cada pieza para que
 * "empate" con las demas: marco contra marco, poste contra marco y poste
 * contra poste. Es Java puro (sin Android) para poder probarlo en cualquier PC.
 *
 * Convencion de semiplano: se conservan los puntos p con  n . p <= c.
 */
public final class MiterGeometry {

    private MiterGeometry() {
    }

    private static final class Plane {
        final double nx, ny, c;

        Plane(double nx, double ny, double c) {
            this.nx = nx;
            this.ny = ny;
            this.c = c;
        }
    }

    // ------------------------------------------------------------------
    // Contornos de piezas interiores
    // ------------------------------------------------------------------

    public static void buildInnerContours(ProjectModel m) {
        List<ProjectModel.CutPiece> pcs = m.innerSegments;
        if (pcs == null || pcs.isEmpty()) return;

        List<Plane> boxLines = boxPlanes(m.innerWidthCm / 2.0, m.innerHeightCm / 2.0);
        List<Plane> shapeLines = m.shape.isBoxShape()
                ? boxLines : polygonPlanes(m);

        // Las soleras van detras de los postes: no se cortan contra ellos ni ellos contra ella.
        List<ProjectModel.CutPiece> noSol = new ArrayList<>();
        for (ProjectModel.CutPiece p : pcs) {
            if (!p.solera) noSol.add(p);
        }

        for (ProjectModel.CutPiece p : pcs) {
            double h = Math.max(0.25, m.faceOf(p) / 2.0);
            if (p.solera) {
                double sdx = p.x2 - p.x1;
                double sdy = p.y2 - p.y1;
                double sl = Math.hypot(sdx, sdy);
                if (sl < 0.1) continue;
                double snx = -sdy / sl * h;
                double sny = sdx / sl * h;
                p.contour2D = new double[][]{
                        {p.x1 + snx, p.y1 + sny}, {p.x2 + snx, p.y2 + sny},
                        {p.x2 - snx, p.y2 - sny}, {p.x1 - snx, p.y1 - sny}};
                continue;
            }
            if (p.fixedContour) continue;
            if (p.anchorPost) {
                // Poste de anclaje: solo se corta (a inglete) contra el larguero de arriba; abajo termina recto sobre su placa.
                List<Plane> topOnly = new ArrayList<>();
                for (Plane pl : shapeLines) {
                    if (pl.ny > 0.3) topOnly.add(pl);
                }
                p.contour2D = buildOne(m, p, h, topOnly, noSol);
                continue;
            }
            List<Plane> frameLines;
            if (p.sourceStrokeIndex >= 0) {
                if (m.shape == ProjectModel.ShapeType.CIRCLE) {
                    // Aro: los barrotes llegan con corte recto (se ajustan a la curva al soldar).
                    frameLines = new ArrayList<>();
                } else if (m.shape == ProjectModel.ShapeType.HEXAGON || m.shape == ProjectModel.ShapeType.OCTAGON
                        || m.shape.isCustomPoly()) {
                    frameLines = shapeLines;
                } else {
                    frameLines = boxLines;
                }
            } else {
                frameLines = shapeLines;
            }
            p.contour2D = buildOne(m, p, h, frameLines, noSol);
        }
    }

    /**
     * Cubo: contornos con el corte ideal de las piezas de una cara (hueco w x h centrado en 0, 0): contra las 4
     * caras del hueco y contra las otras piezas de la misma cara (inglete, corte a la cara del poste, etc.).
     */
    public static void buildPanelContours(ProjectModel m, List<ProjectModel.CutPiece> pcs, double w, double h) {
        if (pcs == null || pcs.isEmpty()) return;
        List<Plane> box = boxPlanes(w / 2.0, h / 2.0);
        List<ProjectModel.CutPiece> noSol = new ArrayList<>();
        for (ProjectModel.CutPiece p : pcs) {
            if (!p.solera) noSol.add(p);
        }
        for (ProjectModel.CutPiece p : pcs) {
            double hf = Math.max(0.25, m.faceOf(p) / 2.0);
            if (p.solera) {
                double sdx = p.x2 - p.x1;
                double sdy = p.y2 - p.y1;
                double sl = Math.hypot(sdx, sdy);
                if (sl < 0.1) continue;
                double snx = -sdy / sl * hf;
                double sny = sdx / sl * hf;
                p.contour2D = new double[][]{
                        {p.x1 + snx, p.y1 + sny}, {p.x2 + snx, p.y2 + sny},
                        {p.x2 - snx, p.y2 - sny}, {p.x1 - snx, p.y1 - sny}};
                continue;
            }
            p.contour2D = buildOne(m, p, hf, box, noSol);
        }
    }

    private static List<Plane> boxPlanes(double hw, double hh) {
        List<Plane> out = new ArrayList<>();
        out.add(new Plane(1, 0, hw));
        out.add(new Plane(-1, 0, hw));
        out.add(new Plane(0, 1, hh));
        out.add(new Plane(0, -1, hh));
        return out;
    }

    /** Planos de las paredes RECTAS del marco interior (arco, esquinas redondeadas, pasamanos inclinado). */
    private static List<Plane> customPlanes(ProjectModel m) {
        List<Plane> out = new ArrayList<>();
        for (double[] w : m.shapeStraightWalls) {
            double dx = w[2] - w[0];
            double dy = w[3] - w[1];
            double l = Math.hypot(dx, dy);
            if (l < 1e-6) continue;
            double nx = dy / l;
            double ny = -dx / l;
            out.add(new Plane(nx, ny, nx * w[0] + ny * w[1]));
        }
        return out;
    }

    private static List<Plane> polygonPlanes(ProjectModel m) {
        if (m.shape.isCustomPoly()) return customPlanes(m);
        int n = m.shape.sides;
        double apothemIn = Math.max(1.0, m.innerWidthCm / 2.0);
        double startAngle = (n == 6) ? 0.0 : (Math.PI / n);
        List<Plane> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double ang = startAngle + Math.PI / n + i * (2.0 * Math.PI / n);
            out.add(new Plane(Math.cos(ang), Math.sin(ang), apothemIn));
        }
        return out;
    }

    private static double[][] buildOne(ProjectModel m, ProjectModel.CutPiece p, double h, List<Plane> frameLines,
                                       List<ProjectModel.CutPiece> all) {
        double dx = p.x2 - p.x1;
        double dy = p.y2 - p.y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return null;
        double ux = dx / len;
        double uy = dy / len;
        double nx = -uy;
        double ny = ux;

        List<Plane> planes = new ArrayList<>(frameLines);
        double[] ext = new double[2];

        for (int end = 0; end < 2; end++) {
            double ex = (end == 0) ? p.x1 : p.x2;
            double ey = (end == 0) ? p.y1 : p.y2;
            double ox = (end == 0) ? -ux : ux;
            double oy = (end == 0) ? -uy : uy;

            // 1) Extremos que coinciden en un mismo punto (rayos al centro): inglete a la bisectriz.
            boolean joined = false;
            for (ProjectModel.CutPiece q : all) {
                if (q == p) continue;
                for (int qe = 0; qe < 2; qe++) {
                    double qx = (qe == 0) ? q.x1 : q.x2;
                    double qy = (qe == 0) ? q.y1 : q.y2;
                    if (Math.hypot(qx - ex, qy - ey) > 0.75) continue;
                    double farX = (qe == 0) ? q.x2 : q.x1;
                    double farY = (qe == 0) ? q.y2 : q.y1;
                    double ql = Math.hypot(farX - qx, farY - qy);
                    if (ql < 0.1) continue;
                    double dqx = (farX - qx) / ql;
                    double dqy = (farY - qy) / ql;
                    double dpx = -ox;
                    double dpy = -oy;
                    double bx = dqx - dpx;
                    double by = dqy - dpy;
                    double bl = Math.hypot(bx, by);
                    if (bl < 1e-6) continue;
                    bx /= bl;
                    by /= bl;
                    planes.add(new Plane(bx, by, bx * ex + by * ey));
                    joined = true;
                }
            }
            if (joined) {
                ext[end] = h * 4.0 + 1.0;
                continue;
            }

            // 2) Contra el marco: se recorta contra todas sus caras; solo se extiende donde toca.
            for (Plane f : frameLines) {
                double d = ox * f.nx + oy * f.ny;
                if (d <= 0.03) continue;
                double sHit = (f.c - (ex * f.nx + ey * f.ny)) / d;
                double hcot = h * Math.sqrt(Math.max(0.0, 1.0 - d * d)) / d;
                if (sHit >= -0.8 && sHit <= hcot + 1.0) {
                    ext[end] = Math.max(ext[end], Math.max(0.0, sHit) + hcot + 0.6);
                }
            }

            // 3) Contra la cara de otro poste.
            Plane bestPost = null;
            double bestErr = Double.MAX_VALUE;
            double bestExt = 0.0;
            for (ProjectModel.CutPiece q : all) {
                if (q == p) continue;
                double qdx = q.x2 - q.x1;
                double qdy = q.y2 - q.y1;
                double qlen = Math.hypot(qdx, qdy);
                if (qlen < 0.1) continue;
                double qux = qdx / qlen;
                double quy = qdy / qlen;
                double qnx = -quy;
                double qny = qux;
                double hq = Math.max(0.25, m.faceOf(q) / 2.0);
                double sv = (ex - q.x1) * qnx + (ey - q.y1) * qny;
                double sgn = (sv >= 0) ? 1.0 : -1.0;
                double fnx = -sgn * qnx;
                double fny = -sgn * qny;
                double fc = fnx * q.x1 + fny * q.y1 - hq;
                double d = ox * fnx + oy * fny;
                if (d <= 0.03) continue;
                double sHit = (fc - (ex * fnx + ey * fny)) / d;
                double hcot = h * Math.sqrt(Math.max(0.0, 1.0 - d * d)) / d;
                if (sHit < -0.8 || sHit > hcot + 1.0) continue;
                double hx = ex + ox * sHit;
                double hy = ey + oy * sHit;
                double tq = (hx - q.x1) * qux + (hy - q.y1) * quy;
                double slack = hq + 1.0;
                if (tq < -slack || tq > qlen + slack) continue;
                double err = Math.abs(sHit - hcot);
                if (err < bestErr) {
                    bestErr = err;
                    bestPost = new Plane(fnx, fny, fc);
                    bestExt = Math.max(0.0, sHit) + hcot + 0.6;
                }
            }
            if (bestPost != null) {
                planes.add(bestPost);
                ext[end] = Math.max(ext[end], bestExt);
            }
        }

        List<double[]> poly = new ArrayList<>();
        poly.add(new double[]{p.x1 - ux * ext[0] + nx * h, p.y1 - uy * ext[0] + ny * h});
        poly.add(new double[]{p.x2 + ux * ext[1] + nx * h, p.y2 + uy * ext[1] + ny * h});
        poly.add(new double[]{p.x2 + ux * ext[1] - nx * h, p.y2 + uy * ext[1] - ny * h});
        poly.add(new double[]{p.x1 - ux * ext[0] - nx * h, p.y1 - uy * ext[0] - ny * h});

        for (Plane pl : planes) {
            poly = clip(poly, pl);
            if (poly.size() < 3) break;
        }
        poly = dedupe(poly);
        if (poly.size() < 3) return null;
        return poly.toArray(new double[0][]);
    }

    private static List<double[]> clip(List<double[]> poly, Plane pl) {
        List<double[]> out = new ArrayList<>();
        int n = poly.size();
        for (int i = 0; i < n; i++) {
            double[] cur = poly.get(i);
            double[] nxt = poly.get((i + 1) % n);
            double dc = pl.nx * cur[0] + pl.ny * cur[1] - pl.c;
            double dn = pl.nx * nxt[0] + pl.ny * nxt[1] - pl.c;
            boolean inC = dc <= 1e-9;
            boolean inN = dn <= 1e-9;
            if (inC) out.add(cur);
            if (inC != inN) {
                double t = dc / (dc - dn);
                out.add(new double[]{cur[0] + t * (nxt[0] - cur[0]), cur[1] + t * (nxt[1] - cur[1])});
            }
        }
        return out;
    }

    private static List<double[]> dedupe(List<double[]> poly) {
        List<double[]> out = new ArrayList<>();
        for (double[] pt : poly) {
            if (!out.isEmpty()) {
                double[] last = out.get(out.size() - 1);
                if (Math.hypot(pt[0] - last[0], pt[1] - last[1]) < 1e-4) continue;
            }
            out.add(pt);
        }
        while (out.size() > 1) {
            double[] a = out.get(0);
            double[] b = out.get(out.size() - 1);
            if (Math.hypot(a[0] - b[0], a[1] - b[1]) < 1e-4) out.remove(out.size() - 1);
            else break;
        }
        return out;
    }

    // ------------------------------------------------------------------
    // Firma de cortes (para numerar piezas iguales con el mismo numero)
    // ------------------------------------------------------------------

    /**
     * Describe como termina cada extremo de la pieza. Cada borde de extremo se mide como el
     * angulo (en grados, a 0.5) entre la cara de corte y la perpendicular al eje de la pieza,
     * con signo. 0 = corte recto. Dos piezas son "iguales" aunque se volteen o se giren, pero
     * un corte paralelo (mismo sentido) NO es igual a uno opuesto (trapecio).
     */
    public static String endSignature(ProjectModel.CutPiece p) {
        // Pieza curva (arco rolado): igual radio y barrido = misma pieza.
        if (p.arcRadiusCm > 0.0) {
            return String.format(java.util.Locale.US, "ARC|%d|%d",
                    Math.round(p.arcRadiusCm * 10.0), Math.round(p.arcSweepDeg));
        }
        double[][] poly = p.contour2D;
        double dx = p.x2 - p.x1;
        double dy = p.y2 - p.y1;
        double len = Math.hypot(dx, dy);
        if (poly == null || poly.length < 3 || len < 0.1) return "0|0";
        double ux = dx / len;
        double uy = dy / len;
        double nx = -uy;
        double ny = ux;

        List<Long> endA = new ArrayList<>();
        List<Long> endB = new ArrayList<>();
        int n = poly.length;
        for (int i = 0; i < n; i++) {
            double[] a = poly[i];
            double[] b = poly[(i + 1) % n];
            double ex = b[0] - a[0];
            double ey = b[1] - a[1];
            double el = Math.hypot(ex, ey);
            if (el < 1e-6) continue;
            double eNorm = ex * nx + ey * ny;
            if (Math.abs(eNorm) / el < 0.02) continue; // borde largo, paralelo al eje
            if (eNorm < 0) {
                ex = -ex;
                ey = -ey;
            }
            double phi = Math.toDegrees(Math.atan2(ex * ux + ey * uy, ex * nx + ey * ny));
            long k = Math.round(phi * 2.0);
            double midS = ((a[0] + b[0]) * 0.5 - p.x1) * ux + ((a[1] + b[1]) * 0.5 - p.y1) * uy;
            if (midS < len * 0.5) endA.add(k);
            else endB.add(k);
        }
        String sa = listKey(endA, false);
        String sb = listKey(endB, false);
        String na = listKey(endA, true);
        String nb = listKey(endB, true);
        String[] combos = new String[]{sa + "|" + sb, sb + "|" + sa, na + "|" + nb, nb + "|" + na};
        Arrays.sort(combos);
        return combos[0];
    }

    private static String listKey(List<Long> vals, boolean negate) {
        List<Long> v = new ArrayList<>();
        for (Long x : vals) v.add(negate ? -x : x);
        java.util.Collections.sort(v);
        if (v.isEmpty()) return "0";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(v.get(i));
        }
        return sb.toString();
    }

    /** Cuantos extremos no son rectos (para ordenar: primero los cortes rectos). */
    public static int complexity(String sig) {
        int c = 0;
        for (String part : sig.split("[|,]")) {
            if (!"0".equals(part) && !part.isEmpty()) c++;
        }
        return c;
    }

    /** Texto extra para la lista: indica si los dos cortes son paralelos u opuestos. */
    public static String senseTag(String sig) {
        String[] ends = sig.split("\\|");
        if (ends.length != 2) return "";
        if (ends[0].contains(",") || ends[1].contains(",")) return "";
        try {
            long a = Long.parseLong(ends[0]);
            long b = Long.parseLong(ends[1]);
            if (a == 0 || b == 0) return "";
            if (a == b) return "Cortes paralelos (mismo sentido)";
            if (a == -b) return "Cortes opuestos (trapecio)";
        } catch (NumberFormatException e) {
            return "";
        }
        return "";
    }

    public static String describeSig(String sig) {
        return String.format(Locale.US, "%s", sig);
    }
}
