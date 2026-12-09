package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Calcula el contorno real (con ángulos de corte) de cada pieza, numera piezas idénticas
 * y deja una lista pieza por pieza para el PDF de taller. No modifica m.cutList ni el stock.
 */
public class PieceAnalyzer {

    private static final double WALL_TOL_CM = 0.45;
    private static final double MIN_WALL_ANGLE_DEG = 12.0;

    public static void analyze(ProjectModel m) {
        m.pieces.clear();
        m.openingPoly = null;
        m.outerPoly = null;
        try {
            analyzeInternal(m);
        } catch (Exception e) {
            m.pieces.clear();
        }
    }

    private static void analyzeInternal(ProjectModel m) {
        buildPolys(m);
        buildFrameContours(m);
        buildInnerContours(m);

        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE;
        for (double[] p : m.openingPoly) {
            minX = Math.min(minX, p[0]);
            minY = Math.min(minY, p[1]);
        }

        List<ProjectModel.PieceDetail> all = new ArrayList<>();
        for (ProjectModel.CutPiece seg : m.outerSegments) {
            ProjectModel.PieceDetail d = describe(seg, "Marco", m.frameProfileName, minX, minY);
            if (d != null) all.add(d);
        }
        for (ProjectModel.CutPiece seg : m.innerSegments) {
            ProjectModel.PieceDetail d = describe(seg, "Interior", m.infillProfileName, minX, minY);
            if (d != null) all.add(d);
        }

        numberGroup(all, "Marco", "M", "Marco");
        numberGroup(all, "Interior", "P", "Poste");

        Collections.sort(all, new Comparator<ProjectModel.PieceDetail>() {
            @Override
            public int compare(ProjectModel.PieceDetail a, ProjectModel.PieceDetail b) {
                int ga = "Marco".equals(a.group) ? 0 : 1;
                int gb = "Marco".equals(b.group) ? 0 : 1;
                if (ga != gb) return ga - gb;
                if (a.number != b.number) return a.number - b.number;
                if (Math.abs(a.centerY - b.centerY) > 0.5) return Double.compare(b.centerY, a.centerY);
                return Double.compare(a.centerX, b.centerX);
            }
        });

        Map<String, Integer> seq = new HashMap<>();
        for (ProjectModel.PieceDetail d : all) {
            Integer n = seq.get(d.label);
            int k = (n == null) ? 1 : n + 1;
            seq.put(d.label, k);
            d.seqInNumber = k;
        }
        for (ProjectModel.PieceDetail d : all) {
            d.totalInNumber = seq.get(d.label);
        }
        m.pieces.addAll(all);
    }

    // ------------------------------------------------------------------ polígonos base

    private static void buildPolys(ProjectModel m) {
        double f = m.frameFaceCm;
        if (m.shape == ProjectModel.ShapeType.RECTANGLE) {
            double hw = m.innerWidthCm / 2.0;
            double hh = m.innerHeightCm / 2.0;
            m.openingPoly = new double[][]{{-hw, -hh}, {hw, -hh}, {hw, hh}, {-hw, hh}};
            m.outerPoly = new double[][]{{-hw - f, -hh - f}, {hw + f, -hh - f}, {hw + f, hh + f}, {-hw - f, hh + f}};
        } else {
            int n = m.shape.sides;
            double aIn = m.innerWidthCm / 2.0;
            double aOut = aIn + f;
            double rIn = aIn / Math.cos(Math.PI / n);
            double rOut = aOut / Math.cos(Math.PI / n);
            double start = (n == 6) ? 0.0 : (Math.PI / n);
            m.openingPoly = new double[n][2];
            m.outerPoly = new double[n][2];
            for (int i = 0; i < n; i++) {
                double ang = start + i * (2.0 * Math.PI / n);
                m.openingPoly[i][0] = rIn * Math.cos(ang);
                m.openingPoly[i][1] = rIn * Math.sin(ang);
                m.outerPoly[i][0] = rOut * Math.cos(ang);
                m.outerPoly[i][1] = rOut * Math.sin(ang);
            }
        }
    }

    private static void buildFrameContours(ProjectModel m) {
        double f = m.frameFaceCm;
        if (m.shape == ProjectModel.ShapeType.RECTANGLE) {
            double hw = m.innerWidthCm / 2.0;
            double hh = m.innerHeightCm / 2.0;
            double hwO = hw + f;
            double hhO = hh + f;
            double[][][] polys;
            if (m.frameMitreCut) {
                polys = new double[][][]{
                        {{-hwO, -hhO}, {hwO, -hhO}, {hw, -hh}, {-hw, -hh}},
                        {{hw, -hh}, {hwO, -hhO}, {hwO, hhO}, {hw, hh}},
                        {{-hw, hh}, {hw, hh}, {hwO, hhO}, {-hwO, hhO}},
                        {{-hwO, -hhO}, {-hw, -hh}, {-hw, hh}, {-hwO, hhO}}
                };
            } else {
                polys = new double[][][]{
                        {{-hwO, -hhO}, {hwO, -hhO}, {hwO, -hh}, {-hwO, -hh}},
                        {{hw, -hh}, {hwO, -hh}, {hwO, hh}, {hw, hh}},
                        {{-hwO, hh}, {hwO, hh}, {hwO, hhO}, {-hwO, hhO}},
                        {{-hwO, -hh}, {-hw, -hh}, {-hw, hh}, {-hwO, hh}}
                };
            }
            for (int i = 0; i < m.outerSegments.size() && i < 4; i++) {
                m.outerSegments.get(i).contour2D = polys[i];
            }
        } else {
            int n = m.shape.sides;
            for (int i = 0; i < m.outerSegments.size() && i < n; i++) {
                int j = (i + 1) % n;
                m.outerSegments.get(i).contour2D = new double[][]{
                        {m.outerPoly[i][0], m.outerPoly[i][1]},
                        {m.outerPoly[j][0], m.outerPoly[j][1]},
                        {m.openingPoly[j][0], m.openingPoly[j][1]},
                        {m.openingPoly[i][0], m.openingPoly[i][1]}
                };
            }
        }
    }

    // ------------------------------------------------------------------ contornos interiores

    private static void buildInnerContours(ProjectModel m) {
        double halfBar = Math.max(0.25, m.infillFaceCm / 2.0);
        List<ProjectModel.CutPiece> segs = m.innerSegments;
        int cnt = segs.size();
        for (int i = 0; i < cnt; i++) {
            ProjectModel.CutPiece s = segs.get(i);
            double dx = s.x2 - s.x1;
            double dy = s.y2 - s.y1;
            double len = Math.hypot(dx, dy);
            if (len < 0.1) continue;
            double ux = dx / len;
            double uy = dy / len;
            double nx = -uy;
            double ny = ux;

            List<double[]> planesA = endPlanes(m, segs, i, s.x1, s.y1, -ux, -uy, halfBar);
            List<double[]> planesB = endPlanes(m, segs, i, s.x2, s.y2, ux, uy, halfBar);

            double extA = planesA.isEmpty() ? 0.0 : (6.0 * halfBar + 3.0);
            double extB = planesB.isEmpty() ? 0.0 : (6.0 * halfBar + 3.0);

            List<double[]> poly = new ArrayList<>();
            poly.add(new double[]{s.x1 - ux * extA + nx * halfBar, s.y1 - uy * extA + ny * halfBar});
            poly.add(new double[]{s.x2 + ux * extB + nx * halfBar, s.y2 + uy * extB + ny * halfBar});
            poly.add(new double[]{s.x2 + ux * extB - nx * halfBar, s.y2 + uy * extB - ny * halfBar});
            poly.add(new double[]{s.x1 - ux * extA - nx * halfBar, s.y1 - uy * extA - ny * halfBar});

            for (double[] pl : planesA) poly = clipHalfPlane(poly, pl);
            for (double[] pl : planesB) poly = clipHalfPlane(poly, pl);

            if (poly.size() >= 3) {
                double[][] out = new double[poly.size()][2];
                for (int k = 0; k < out.length; k++) out[k] = poly.get(k);
                s.contour2D = out;
            }
        }
    }

    /** Planos {px, py, nx, ny}: se conserva el lado donde (p - punto)·normal >= 0. */
    private static List<double[]> endPlanes(ProjectModel m, List<ProjectModel.CutPiece> segs, int self,
                                            double px, double py, double outX, double outY, double halfBar) {
        List<double[]> res = new ArrayList<>();

        // 1) paredes del marco (borde interior)
        double[][] op = m.openingPoly;
        int n = op.length;
        for (int e = 0; e < n; e++) {
            double[] a = op[e];
            double[] b = op[(e + 1) % n];
            double ex = b[0] - a[0];
            double ey = b[1] - a[1];
            double el = Math.hypot(ex, ey);
            if (el < 1e-6) continue;
            double wx = ex / el;
            double wy = ey / el;
            double dist = distPointSegment(px, py, a[0], a[1], b[0], b[1]);
            if (dist > WALL_TOL_CM) continue;
            if (angleBetweenDeg(outX, outY, wx, wy) < MIN_WALL_ANGLE_DEG) continue;
            double nxw = -wy;
            double nyw = wx;
            double mx = 0.0 - a[0];
            double my = 0.0 - a[1];
            if (mx * nxw + my * nyw < 0) {
                nxw = -nxw;
                nyw = -nyw;
            }
            res.add(new double[]{a[0], a[1], nxw, nyw});
            if (res.size() >= 2) return res;
        }
        if (!res.isEmpty()) return res;

        // 2) cara de otro poste
        double bestErr = Double.MAX_VALUE;
        double[] best = null;
        for (int j = 0; j < segs.size(); j++) {
            if (j == self) continue;
            ProjectModel.CutPiece o = segs.get(j);
            double ox = o.x2 - o.x1;
            double oy = o.y2 - o.y1;
            double ol = Math.hypot(ox, oy);
            if (ol < 0.1) continue;
            double wx = ox / ol;
            double wy = oy / ol;
            if (angleBetweenDeg(outX, outY, wx, wy) < MIN_WALL_ANGLE_DEG) continue;
            double t = (px - o.x1) * wx + (py - o.y1) * wy;
            if (t < -halfBar - 0.5 || t > ol + halfBar + 0.5) continue;
            double perp = (px - o.x1) * (-wy) + (py - o.y1) * wx;
            double err = Math.abs(Math.abs(perp) - halfBar);
            if (err < 0.5 && err < bestErr) {
                bestErr = err;
                double sgn = perp >= 0 ? 1.0 : -1.0;
                double fx = o.x1 + (-wy) * halfBar * sgn;
                double fy = o.y1 + wx * halfBar * sgn;
                best = new double[]{fx, fy, (-wy) * sgn, wx * sgn};
            }
        }
        if (best != null) {
            res.add(best);
            return res;
        }

        // 3) puntas que se juntan en un mismo punto (rayos al centro): bisectrices
        for (int j = 0; j < segs.size(); j++) {
            if (j == self) continue;
            ProjectModel.CutPiece o = segs.get(j);
            double[] other = null;
            double od1 = Math.hypot(o.x1 - px, o.y1 - py);
            double od2 = Math.hypot(o.x2 - px, o.y2 - py);
            double ox, oy;
            if (od1 < 0.6) {
                ox = o.x2 - o.x1;
                oy = o.y2 - o.y1;
            } else if (od2 < 0.6) {
                ox = o.x1 - o.x2;
                oy = o.y1 - o.y2;
            } else {
                continue;
            }
            double ol = Math.hypot(ox, oy);
            if (ol < 0.1) continue;
            double dX = -outX; // dirección de la pieza alejándose de la punta
            double dY = -outY;
            double oux = ox / ol;
            double ouy = oy / ol;
            if (angleBetweenDeg(dX, dY, oux, ouy) < 5.0) continue;
            double nx = dX - oux;
            double ny = dY - ouy;
            double nl = Math.hypot(nx, ny);
            if (nl < 1e-6) continue;
            res.add(new double[]{px, py, nx / nl, ny / nl});
        }
        return res;
    }

    private static double angleBetweenDeg(double ax, double ay, double bx, double by) {
        double la = Math.hypot(ax, ay);
        double lb = Math.hypot(bx, by);
        if (la < 1e-9 || lb < 1e-9) return 90.0;
        double c = Math.abs((ax * bx + ay * by) / (la * lb));
        return Math.toDegrees(Math.acos(Math.min(1.0, c)));
    }

    private static double distPointSegment(double px, double py, double ax, double ay, double bx, double by) {
        double vx = bx - ax;
        double vy = by - ay;
        double l2 = vx * vx + vy * vy;
        double t = l2 < 1e-12 ? 0.0 : ((px - ax) * vx + (py - ay) * vy) / l2;
        t = Math.max(0.0, Math.min(1.0, t));
        return Math.hypot(px - (ax + t * vx), py - (ay + t * vy));
    }

    private static List<double[]> clipHalfPlane(List<double[]> poly, double[] pl) {
        List<double[]> out = new ArrayList<>();
        int n = poly.size();
        for (int i = 0; i < n; i++) {
            double[] cur = poly.get(i);
            double[] prev = poly.get((i + n - 1) % n);
            double dc = (cur[0] - pl[0]) * pl[2] + (cur[1] - pl[1]) * pl[3];
            double dp = (prev[0] - pl[0]) * pl[2] + (prev[1] - pl[1]) * pl[3];
            boolean cIn = dc >= -1e-9;
            boolean pIn = dp >= -1e-9;
            if (cIn) {
                if (!pIn) out.add(intersect(prev, cur, dp, dc));
                out.add(new double[]{cur[0], cur[1]});
            } else if (pIn) {
                out.add(intersect(prev, cur, dp, dc));
            }
        }
        return dedupe(out);
    }

    private static double[] intersect(double[] a, double[] b, double da, double db) {
        double t = da / (da - db);
        return new double[]{a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1])};
    }

    private static List<double[]> dedupe(List<double[]> pts) {
        List<double[]> out = new ArrayList<>();
        for (double[] p : pts) {
            if (out.isEmpty() || Math.hypot(p[0] - out.get(out.size() - 1)[0], p[1] - out.get(out.size() - 1)[1]) > 1e-6) {
                out.add(p);
            }
        }
        if (out.size() > 1) {
            double[] f = out.get(0);
            double[] l = out.get(out.size() - 1);
            if (Math.hypot(f[0] - l[0], f[1] - l[1]) <= 1e-6) out.remove(out.size() - 1);
        }
        return out;
    }

    // ------------------------------------------------------------------ descripción de piezas

    private static class EndInfo {
        int kind;           // 0 recto, 1 un ángulo, 2 punta doble
        double ang1 = 90.0;
        double ang2 = 90.0;
        int longSide = 0;
        String spec = "S";
    }

    private static ProjectModel.PieceDetail describe(ProjectModel.CutPiece seg, String group, String profile,
                                                     double minX, double minY) {
        double[][] poly = seg.contour2D;
        if (poly == null || poly.length < 3) return null;

        double dx = seg.x2 - seg.x1;
        double dy = seg.y2 - seg.y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return null;
        double ux = dx / len;
        double uy = dy / len;
        // orientación canónica: A = abajo / izquierda, B = arriba / derecha
        if (uy < -1e-6 || (Math.abs(uy) <= 1e-6 && ux < 0)) {
            ux = -ux;
            uy = -uy;
        }
        double nx = -uy;
        double ny = ux;

        double cx = 0, cy = 0;
        for (double[] p : poly) {
            cx += p[0];
            cy += p[1];
        }
        cx /= poly.length;
        cy /= poly.length;

        double tMin = Double.MAX_VALUE, tMax = -Double.MAX_VALUE;
        for (double[] p : poly) {
            double t = (p[0] - cx) * ux + (p[1] - cy) * uy;
            tMin = Math.min(tMin, t);
            tMax = Math.max(tMax, t);
        }

        EndInfo a = endInfo(poly, ux, uy, nx, ny, cx, cy, false);
        EndInfo b = endInfo(poly, ux, uy, nx, ny, cx, cy, true);

        ProjectModel.PieceDetail d = new ProjectModel.PieceDetail();
        d.group = group;
        d.profileName = profile;
        d.lengthCm = tMax - tMin;
        d.contour = poly;
        d.centerX = cx;
        d.centerY = cy;
        d.ux = ux;
        d.uy = uy;
        d.posXFromCornerCm = cx - minX;
        d.posYFromCornerCm = cy - minY;

        boolean vertical = Math.abs(ux) < 0.08;
        boolean horizontal = Math.abs(uy) < 0.08;
        String nameA = vertical ? "abajo" : (horizontal ? "izq." : "inferior");
        String nameB = vertical ? "arriba" : (horizontal ? "der." : "superior");
        d.endADesc = "A (" + nameA + "): " + endText(a, nx, ny);
        d.endBDesc = "B (" + nameB + "): " + endText(b, nx, ny);

        String rel = "";
        if (a.kind == 1 && b.kind == 1) {
            rel = (a.longSide != b.longSide) ? "|paralelos" : "|opuestos";
        }
        String sA = a.spec;
        String sB = b.spec;
        String lo = sA.compareTo(sB) <= 0 ? sA : sB;
        String hi = sA.compareTo(sB) <= 0 ? sB : sA;
        d.keyText = String.format(Locale.US, "%.1f|%s|%s%s", d.lengthCm, lo, hi, rel);
        return d;
    }

    private static String sideName(double nx, double ny, int sign) {
        double sx = nx * sign;
        double sy = ny * sign;
        if (Math.abs(sx) > 0.3) return sx < 0 ? "izq." : "der.";
        return sy < 0 ? "abajo" : "arriba";
    }

    private static String endText(EndInfo e, double nx, double ny) {
        if (e.kind == 0) return "90° recto (0° tronz.)";
        if (e.kind == 1) {
            return String.format(Locale.US, "%.1f° tubo (%.1f° tronz.), lado largo %s",
                    e.ang1, Math.abs(90.0 - e.ang1), sideName(nx, ny, e.longSide));
        }
        return String.format(Locale.US, "punta doble %.1f° / %.1f° tubo", e.ang1, e.ang2);
    }

    private static EndInfo endInfo(double[][] poly, double ux, double uy, double nx, double ny,
                                   double cx, double cy, boolean endB) {
        List<Double> angles = new ArrayList<>();
        int n = poly.length;
        for (int i = 0; i < n; i++) {
            double[] p = poly[i];
            double[] q = poly[(i + 1) % n];
            double ex = q[0] - p[0];
            double ey = q[1] - p[1];
            double el = Math.hypot(ex, ey);
            if (el < 0.05) continue;
            double sinA = Math.abs(ex * uy - ey * ux) / el;
            if (sinA < 0.02) continue;
            double tm = ((p[0] + q[0]) / 2.0 - cx) * ux + ((p[1] + q[1]) / 2.0 - cy) * uy;
            if ((tm > 0) != endB) continue;
            angles.add(Math.toDegrees(Math.asin(Math.min(1.0, sinA))));
        }
        EndInfo e = new EndInfo();
        if (angles.isEmpty()) return e;
        Collections.sort(angles, Collections.reverseOrder());
        if (angles.size() == 1) {
            double ang = angles.get(0);
            if (ang > 89.0) return e;
            e.kind = 1;
            e.ang1 = ang;
            e.spec = String.format(Locale.US, "A%.1f", ang);
            double tPlus = endB ? -1e18 : 1e18;
            double tMinus = endB ? -1e18 : 1e18;
            for (double[] p : poly) {
                double s = (p[0] - cx) * nx + (p[1] - cy) * ny;
                double t = (p[0] - cx) * ux + (p[1] - cy) * uy;
                if (s > 0.05) tPlus = endB ? Math.max(tPlus, t) : Math.min(tPlus, t);
                else if (s < -0.05) tMinus = endB ? Math.max(tMinus, t) : Math.min(tMinus, t);
            }
            if (endB) e.longSide = tPlus >= tMinus ? 1 : -1;
            else e.longSide = tPlus <= tMinus ? 1 : -1;
        } else {
            e.kind = 2;
            e.ang1 = angles.get(0);
            e.ang2 = angles.get(1);
            e.spec = String.format(Locale.US, "T%.1f,%.1f", e.ang1, e.ang2);
        }
        return e;
    }

    // ------------------------------------------------------------------ numeración

    private static void numberGroup(List<ProjectModel.PieceDetail> all, String group, String prefix, String word) {
        Map<String, Double> keyLen = new LinkedHashMap<>();
        for (ProjectModel.PieceDetail d : all) {
            if (group.equals(d.group)) keyLen.put(d.keyText, d.lengthCm);
        }
        List<String> keys = new ArrayList<>(keyLen.keySet());
        final Map<String, Double> lens = keyLen;
        Collections.sort(keys, new Comparator<String>() {
            @Override
            public int compare(String x, String y) {
                int c = Double.compare(lens.get(x), lens.get(y));
                return c != 0 ? c : x.compareTo(y);
            }
        });
        Map<String, Integer> num = new HashMap<>();
        for (int i = 0; i < keys.size(); i++) num.put(keys.get(i), i + 1);
        for (ProjectModel.PieceDetail d : all) {
            if (!group.equals(d.group)) continue;
            d.number = num.get(d.keyText);
            d.label = prefix + d.number;
            d.fullName = word + " " + d.number;
        }
    }
}
