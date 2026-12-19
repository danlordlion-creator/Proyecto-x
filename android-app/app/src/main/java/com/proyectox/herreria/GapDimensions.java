package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Calcula las cotas de los espacios libres entre postes (y entre un poste y el marco).
 *
 * Reglas:
 *  - Solo se miden espacios entre piezas paralelas que se ven de frente (se traslapan a lo largo de su eje)
 *    y que no tienen otra pieza en medio.
 *  - Varios espacios del mismo tamano, misma orientacion y encadenados (cada uno comparte un poste con
 *    el siguiente) forman un tramo: solo se devuelve UNA cota por tramo.
 *  - Otra orientacion u otro tamano = otro grupo = otra cota.
 *
 * Es Java puro (sin Android) para poder probarlo en cualquier PC.
 */
public final class GapDimensions {

    private GapDimensions() {
    }

    public static final class Gap {
        /** Punto sobre la cara del primer elemento (cm). */
        public double p1x, p1y;
        /** Punto sobre la cara del segundo elemento (cm). */
        public double p2x, p2y;
        /** Direccion del eje de los postes (unitario). */
        public double ux, uy;
        /** Tamano del espacio libre en cm. */
        public double sizeCm;
        /** Largo del traslape entre los dos elementos (para elegir la cota representante). */
        public double overlapCm;
        /** false = luz libre entre caras; true = medida de centro a centro (eje a eje). */
        public boolean centerToCenter;
        /** Normal al eje de los postes (unitaria) y sentido de A hacia B. */
        public double nx, ny, sgn;
        /** Medio ancho de cada elemento (0 si es el muro del marco). */
        public double aHalf, bHalf;
        /** Rango de posicion transversal que ocupa el espacio (entre las dos caras). */
        public double oLo, oHi;
        /** true = cota de medida EXTERIOR del marco (ancho si extSide es 0/1, alto si es 2/3). */
        public boolean exterior;
        /** Lado donde se dibuja la cota exterior: 0 = arriba, 1 = abajo, 2 = izquierda, 3 = derecha. */
        public int extSide;
        /**
         * Como se mide el espacio: 0 = perpendicular a los postes (de siempre; en diagonal si los postes van
         * inclinados), 1 = en vertical, 2 = en horizontal.
         */
        public int measure;
        /**
         * Cota de un poste en diagonal (0 = no es; 1 = si). Es UNA sola cota con la medida de cada punta del poste
         * (diagParts), dibujada por fuera del marco principal. Cada punta: {tipo, punta, lado, p1x, p1y, p2x, p2y,
         * medida} con tipo DIAG_ALT (altura: de la cara de adentro del marco de abajo a la cara de abajo de la
         * diagonal, medida sobre la cara del marco o del poste donde topa) o DIAG_DIST (distancia: de la cara de
         * adentro del marco izquierdo a la cara izquierda de la diagonal, medida sobre la cara donde topa); punta 0 =
         * inicial (la de la izquierda), 1 = final; lado 0 arriba, 1 abajo, 2 izquierda, 3 derecha.
         */
        public int diag;
        /**
         * Hexagono y octagono: 0 = cota de siempre, 1 = medida por dentro del marco entre las caras internas mas
         * alejadas (se dibuja afuera como las exteriores: arriba el ancho, a la izquierda el alto), 2 = largo de una
         * arista exterior del marco (se dibuja afuera, paralela a la arista).
         */
        public int special;
        public double[][] diagParts;
        /** Centro de la diagonal acotada (para no repetir la misma cota). */
        public double diagKx, diagKy;
        // uso interno
        int aId, bId;
        boolean aWall, bWall;
        int bucket;
        double sLo, sHi, sCur;   // rango y posicion actual de la cota a lo largo del eje

        public Gap copy() {
            Gap g = new Gap();
            g.p1x = p1x; g.p1y = p1y; g.p2x = p2x; g.p2y = p2y;
            g.ux = ux; g.uy = uy;
            g.sizeCm = sizeCm; g.overlapCm = overlapCm;
            g.centerToCenter = centerToCenter;
            g.nx = nx; g.ny = ny; g.sgn = sgn;
            g.aHalf = aHalf; g.bHalf = bHalf;
            g.oLo = oLo; g.oHi = oHi;
            g.aId = aId; g.bId = bId; g.aWall = aWall; g.bWall = bWall;
            g.bucket = bucket; g.sLo = sLo; g.sHi = sHi; g.sCur = sCur;
            g.exterior = exterior; g.extSide = extSide;
            g.measure = measure;
            g.diag = diag;
            g.special = special;
            if (diagParts != null) {
                g.diagParts = new double[diagParts.length][];
                for (int i = 0; i < diagParts.length; i++) g.diagParts[i] = diagParts[i].clone();
            }
            g.diagKx = diagKx;
            g.diagKy = diagKy;
            return g;
        }

        /** La misma cota movida (dx, dy) cm; los numeros de pieza se recorren 'idOff' (otra hoja de la puerta). */
        void shift(double dx, double dy, int idOff) {
            p1x += dx;
            p1y += dy;
            p2x += dx;
            p2y += dy;
            double su = dx * ux + dy * uy;
            sLo += su;
            sHi += su;
            sCur += su;
            double sn = dx * nx + dy * ny;
            oLo += sn;
            oHi += sn;
            diagKx += dx;
            diagKy += dy;
            if (diagParts != null) {
                for (double[] dp : diagParts) {
                    if (dp.length >= 7) {
                        dp[3] += dx;
                        dp[4] += dy;
                        dp[5] += dx;
                        dp[6] += dy;
                    }
                }
            }
            if (idOff != 0) {
                aId += idOff;
                bId += idOff;
            }
        }

        /** true = se dibuja afuera del marco, a un lado (medidas exteriores y cotas de diagonales). */
        public boolean outside() {
            return exterior || diag > 0 || special == 2;
        }

        /** Direccion de medida (de la cara A a la cara B) y su componente sobre la normal; null si no aplica. */
        double[] measureDir() {
            if (measure == 0) return new double[]{sgn * nx, sgn * ny, 1.0};
            double dx = (measure == 1) ? 0.0 : 1.0;
            double dy = (measure == 1) ? 1.0 : 0.0;
            double dn = (nx * dx + ny * dy) * sgn;
            if (dn < 0) {
                dx = -dx;
                dy = -dy;
                dn = -dn;
            }
            if (dn < 0.15) return null;
            return new double[]{dx, dy, dn};
        }

        /**
         * La misma cota (de luz, entre caras) pero medida en vertical (vertical = true) u horizontal, en el lugar
         * de su espacio donde las dos puntas quedan sobre las caras; null si no cabe.
         */
        Gap axisAligned(boolean vertical) {
            if (outside() || centerToCenter || measure != 0) return null;
            Gap v = copy();
            v.measure = vertical ? 1 : 2;
            double[] d = v.measureDir();
            if (d == null) return null;
            double len = sizeCm / d[2];
            double along = (ux * d[0] + uy * d[1]) * len;
            double lo = Math.max(sLo, sLo - along) + 0.5;
            double hi = Math.min(sHi, sHi - along) - 0.5;
            if (hi < lo) return null;
            double s1 = (lo + hi) / 2.0;
            v.p1x = p1x + ux * (s1 - sCur);
            v.p1y = p1y + uy * (s1 - sCur);
            v.p2x = v.p1x + d[0] * len;
            v.p2y = v.p1y + d[1] * len;
            v.sizeCm = len;
            v.sLo = lo - 0.5;
            v.sHi = hi + 0.5;
            v.sCur = s1;
            return v;
        }

        /**
         * Cota de medida exterior del marco. Los puntos p1 / p2 son las esquinas exteriores del lado tocado:
         * arriba / abajo = ancho total, izquierda / derecha = alto (largo) total.
         */
        public static Gap exteriorGap(double minX, double minY, double maxX, double maxY, int side) {
            Gap g = new Gap();
            g.exterior = true;
            g.extSide = side;
            g.centerToCenter = false;
            switch (side) {
                case 0:
                    g.p1x = minX; g.p1y = maxY; g.p2x = maxX; g.p2y = maxY;
                    g.ux = 1; g.uy = 0; g.nx = 0; g.ny = 1;
                    break;
                case 1:
                    g.p1x = minX; g.p1y = minY; g.p2x = maxX; g.p2y = minY;
                    g.ux = 1; g.uy = 0; g.nx = 0; g.ny = -1;
                    break;
                case 2:
                    g.p1x = minX; g.p1y = minY; g.p2x = minX; g.p2y = maxY;
                    g.ux = 0; g.uy = 1; g.nx = -1; g.ny = 0;
                    break;
                default:
                    g.p1x = maxX; g.p1y = minY; g.p2x = maxX; g.p2y = maxY;
                    g.ux = 0; g.uy = 1; g.nx = 1; g.ny = 0;
                    break;
            }
            g.sizeCm = Math.hypot(g.p2x - g.p1x, g.p2y - g.p1y);
            g.sgn = 1.0;
            g.aId = -1000 - side;
            g.bId = -1000;
            g.bucket = -1;
            return g;
        }

        /** Misma cota pero medida como luz libre (false) o de centro a centro (true). */
        public Gap withKind(boolean center) {
            if (outside()) return copy();
            Gap g = copy();
            if (center == centerToCenter) return g;
            double[] md = measureDir();
            if (md == null) return g;
            double ka = aHalf / md[2];
            double kb = bHalf / md[2];
            if (center) {
                g.p1x -= ka * md[0];
                g.p1y -= ka * md[1];
                g.p2x += kb * md[0];
                g.p2y += kb * md[1];
                g.sizeCm = sizeCm + ka + kb;
            } else {
                g.p1x += ka * md[0];
                g.p1y += ka * md[1];
                g.p2x -= kb * md[0];
                g.p2y -= kb * md[1];
                g.sizeCm = sizeCm - ka - kb;
            }
            g.centerToCenter = center;
            return g;
        }

        /** Misma cota deslizada a la posicion s (cm medidos a lo largo del eje de los postes). */
        public Gap placedAt(double s) {
            if (outside()) return copy();
            Gap g = copy();
            double lo = sLo + 0.5;
            double hi = sHi - 0.5;
            double t = (hi > lo) ? Math.max(lo, Math.min(hi, s)) : (sLo + sHi) / 2.0;
            double shift = t - sCur;
            g.p1x += ux * shift;
            g.p1y += uy * shift;
            g.p2x += ux * shift;
            g.p2y += uy * shift;
            g.sCur = t;
            return g;
        }

        /** Texto de la cota: "12.3" (luz) o "12.3 c/c" (centro a centro). */
        public String label() {
            if (diag > 0 && diagParts != null) {
                StringBuilder sb = new StringBuilder();
                for (int k = 0; k < diagParts.length; k++) {
                    if (k > 0) sb.append(" | ");
                    sb.append(partLabel(k));
                }
                return sb.toString();
            }
            return String.format(Locale.US, centerToCenter ? "%.1f c/c" : "%.1f", sizeCm);
        }

        /** Texto de una punta de la cota de una diagonal: "25.0 (Alt. inicial)". */
        public String partLabel(int k) {
            double[] q = diagParts[k];
            String n = (int) q[0] == DIAG_ALT ? ((int) q[1] == 0 ? "Alt. inicial" : "Alt. final")
                    : ((int) q[1] == 0 ? "Dist. inicial" : "Dist. final");
            return String.format(Locale.US, "%.1f (%s)", q[7], n);
        }

        /** Mismo espacio (los dos elementos) y mismo tipo de cota. */
        public boolean sameSpace(Gap o) {
            if (o != null && (special > 0 || o.special > 0)) {
                // Medidas por dentro del hexagono / octagono y aristas: cada una es su propio lugar.
                return special == o.special && extSide == o.extSide && (special != 2 || aId == o.aId);
            }
            if (o != null && (diag > 0 || o.diag > 0)) {
                return diag == o.diag && Math.abs(diagKx - o.diagKx) < 0.3 && Math.abs(diagKy - o.diagKy) < 0.3;
            }
            if (o != null && (exterior || o.exterior)) {
                return exterior == o.exterior && extSide == o.extSide;
            }
            return o != null && aId == o.aId && bId == o.bId && bucket == o.bucket
                    && centerToCenter == o.centerToCenter && measure == o.measure;
        }

        /** Punto medio de la cota en cm. */
        public double midX() {
            return (p1x + p2x) / 2.0;
        }

        public double midY() {
            return (p1y + p2y) / 2.0;
        }

        /** Distancia (cm) de un punto del dibujo al espacio; 0 si cae dentro. */
        public double distanceToSpace(double x, double y) {
            double s = x * ux + y * uy;
            double o = x * nx + y * ny;
            double ds = Math.max(0.0, Math.max(sLo - s, s - sHi));
            double dO = Math.max(0.0, Math.max(oLo - o, o - oHi));
            return Math.hypot(ds, dO);
        }

        /** Posicion a lo largo del eje de un punto del dibujo. */
        public double alongAxis(double x, double y) {
            return x * ux + y * uy;
        }
    }

    public static final int DIAG_ALT = 1;
    public static final int DIAG_DIST = 2;

    private static final class Elem {
        int id;
        boolean wall;
        double cx, cy;      // centro (poste) o punto del muro
        double ux, uy;      // direccion del eje (theta en [0, pi))
        double half;        // medio ancho (0 para muros)
        double e1, e2;      // extremos proyectados en el eje de su cubeta (se llenan por cubeta)
        double theta;
        ProjectModel.CutPiece piece;
    }

    private static final double ANG_TOL = Math.toRadians(1.5);
    private static final double MIN_GAP_CM = 0.3;
    private static final double MIN_OVERLAP_CM = 1.0;
    private static final double SIZE_TOL_CM = 0.2;
    private static final double POS_ALONG_OVERLAP = 0.28;

    private static final class Collected {
        final List<Gap> all = new ArrayList<>();
        int[] lineOf = new int[0];
    }

    /**
     * Todos los espacios medibles (uno por cada par de elementos paralelos con espacio libre),
     * sin agrupar. Sirve para que el editor de cotas deje agregar una cota en cualquier espacio.
     */
    public static List<Gap> computeCandidates(ProjectModel m) {
        if (DoorLeaves.on(m)) return doorGaps(m, true);
        if (isCirclePizza(m)) return radialGaps(m);
        Collected c = collect(m);
        List<Gap> out = new ArrayList<>();
        if (c != null) {
            for (Gap g : c.all) out.add(g.copy());
        }
        Gap dg = cubeDoorGap(m);
        if (dg != null) out.add(dg);
        return out;
    }

    /**
     * Cubo, cara delantera: cota de la luz de 1/8" entre la orilla derecha de la puerta y el marco del cubo (poste o
     * vertical del marco de la puerta). null en las demas.
     */
    private static Gap cubeDoorGap(ProjectModel m) {
        if (m == null || !m.shape.isCube() || m.cubeData == null || m.cubeViewFace != 0) return null;
        CubeBox.Data d = m.cubeData;
        double xa = d.doorW / 2.0;
        double xb = xa + CubeBox.GAP_CM;
        double y0 = d.doorCy - d.doorH / 2.0;
        double y1 = d.doorCy + d.doorH / 2.0;
        Gap g = new Gap();
        g.ux = 0.0;
        g.uy = 1.0;
        g.nx = -1.0;
        g.ny = 0.0;
        g.sgn = -1.0;
        double s = y0 + 0.28 * (y1 - y0);
        g.p1x = xa;
        g.p1y = s;
        g.p2x = xb;
        g.p2y = s;
        g.sizeCm = CubeBox.GAP_CM;
        g.overlapCm = y1 - y0;
        g.aId = -5000;
        g.bId = -5001;
        g.aWall = false;
        g.bWall = true;
        g.bucket = -5;
        g.sLo = y0;
        g.sHi = y1;
        g.sCur = s;
        g.aHalf = 0.0;
        g.bHalf = 0.0;
        g.oLo = -xb;
        g.oHi = -xa;
        return g;
    }

    private static Collected collect(ProjectModel m) {
        if (m == null || m.innerSegments == null || m.innerSegments.isEmpty()) return null;

        List<Elem> elems = new ArrayList<>();
        int id = 0;
        for (ProjectModel.CutPiece p : m.innerSegments) {
            if (p.solera || p.noGap) continue;
            double dx = p.x2 - p.x1;
            double dy = p.y2 - p.y1;
            double len = Math.hypot(dx, dy);
            if (len < 1.0) continue;
            Elem e = new Elem();
            e.id = id++;
            e.wall = false;
            e.cx = (p.x1 + p.x2) / 2.0;
            e.cy = (p.y1 + p.y2) / 2.0;
            setDir(e, dx / len, dy / len);
            e.half = Math.max(0.25, m.faceOf(p) / 2.0);
            e.piece = p;
            elems.add(e);
        }
        if (elems.isEmpty()) return null;

        List<double[]> wallDefs = wallDefinitions(m);
        List<double[][]> wallEnds = new ArrayList<>();
        for (double[] w : wallDefs) {
            Elem e = new Elem();
            e.id = id++;
            e.wall = true;
            e.cx = w[0];
            e.cy = w[1];
            setDir(e, w[2], w[3]);
            e.half = 0.0;
            elems.add(e);
            wallEnds.add(new double[][]{{w[4], w[5]}, {w[6], w[7]}});
        }

        // Extremos de cada elemento (en coordenadas del modelo) para proyectarlos luego.
        double[][][] ends = new double[elems.size()][2][2];
        int wi = 0;
        for (Elem e : elems) {
            if (!e.wall) {
                ends[e.id][0] = new double[]{e.piece.x1, e.piece.y1};
                ends[e.id][1] = new double[]{e.piece.x2, e.piece.y2};
            } else {
                double[][] we = wallEnds.get(wi++);
                ends[e.id][0] = we[0];
                ends[e.id][1] = we[1];
            }
        }

        // Cubetas por orientacion
        List<Integer> bucketOf = new ArrayList<>();
        List<Double> bucketTheta = new ArrayList<>();
        for (Elem e : elems) {
            int b = -1;
            for (int k = 0; k < bucketTheta.size(); k++) {
                double d = Math.abs(bucketTheta.get(k) - e.theta);
                if (d < ANG_TOL || Math.abs(d - Math.PI) < ANG_TOL) {
                    b = k;
                    break;
                }
            }
            if (b < 0) {
                bucketTheta.add(e.theta);
                b = bucketTheta.size() - 1;
            }
            bucketOf.add(b);
        }

        int[] lineOf = new int[elems.size()];
        for (int i = 0; i < lineOf.length; i++) lineOf[i] = i;
        List<Gap> all = new ArrayList<>();
        for (int b = 0; b < bucketTheta.size(); b++) {
            double th = bucketTheta.get(b);
            double ux = Math.cos(th);
            double uy = Math.sin(th);
            double nx = -uy;
            double ny = ux;

            List<Elem> members = new ArrayList<>();
            for (int i = 0; i < elems.size(); i++) {
                if (bucketOf.get(i) == b) members.add(elems.get(i));
            }
            int n = members.size();
            double[] off = new double[n];
            double[] lo = new double[n];
            double[] hi = new double[n];
            for (int i = 0; i < n; i++) {
                Elem e = members.get(i);
                off[i] = e.cx * nx + e.cy * ny;
                double a = ends[e.id][0][0] * ux + ends[e.id][0][1] * uy;
                double c = ends[e.id][1][0] * ux + ends[e.id][1][1] * uy;
                lo[i] = Math.min(a, c);
                hi[i] = Math.max(a, c);
            }

            // Postes colineales que se tocan (rayos opuestos, p. ej.) cuentan como un mismo poste.
            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    if (members.get(i).wall || members.get(j).wall) continue;
                    // Tramos de una misma barra partida (cuadriculas) cuentan como una sola barra.
                    ProjectModel.CutPiece pi = members.get(i).piece;
                    ProjectModel.CutPiece pj = members.get(j).piece;
                    if (pi != null && pj != null && pi.lineId >= 0 && pi.lineId == pj.lineId) {
                        union(lineOf, members.get(i).id, members.get(j).id);
                        continue;
                    }
                    if (Math.abs(off[i] - off[j]) < 0.3 && lo[j] <= hi[i] + 1.5 && lo[i] <= hi[j] + 1.5) {
                        union(lineOf, members.get(i).id, members.get(j).id);
                    }
                }
            }

            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    Elem A = members.get(i);
                    Elem B = members.get(j);
                    if (A.wall && B.wall) continue;
                    double sepC = Math.abs(off[i] - off[j]);
                    double gap = sepC - A.half - B.half;
                    if (gap < MIN_GAP_CM) continue;
                    double ovLo = Math.max(lo[i], lo[j]);
                    double ovHi = Math.min(hi[i], hi[j]);
                    double ovLen = ovHi - ovLo;
                    if (ovLen < MIN_OVERLAP_CM) continue;

                    double oMin = Math.min(off[i], off[j]);
                    double oMax = Math.max(off[i], off[j]);
                    boolean blocked = false;
                    for (int k = 0; k < n && !blocked; k++) {
                        if (k == i || k == j) continue;
                        if (off[k] > oMin + 0.05 && off[k] < oMax - 0.05) {
                            double l2 = Math.max(ovLo, lo[k]);
                            double h2 = Math.min(ovHi, hi[k]);
                            if (h2 - l2 > 0.5) blocked = true;
                        }
                    }
                    if (blocked) continue;

                    double sgn = (off[j] >= off[i]) ? 1.0 : -1.0;
                    double s = ovLo + POS_ALONG_OVERLAP * ovLen;
                    double oA = off[i] + sgn * A.half;
                    double oB = off[j] - sgn * B.half;

                    Gap g = new Gap();
                    g.p1x = s * ux + oA * nx;
                    g.p1y = s * uy + oA * ny;
                    g.p2x = s * ux + oB * nx;
                    g.p2y = s * uy + oB * ny;
                    g.ux = ux;
                    g.uy = uy;
                    g.sizeCm = gap;
                    g.overlapCm = ovLen;
                    g.aId = A.id;
                    g.bId = B.id;
                    g.aWall = A.wall;
                    g.bWall = B.wall;
                    g.bucket = b;
                    g.sLo = ovLo;
                    g.sHi = ovHi;
                    g.sCur = s;
                    g.nx = nx;
                    g.ny = ny;
                    g.sgn = sgn;
                    g.aHalf = A.half;
                    g.bHalf = B.half;
                    g.oLo = Math.min(oA, oB);
                    g.oHi = Math.max(oA, oB);
                    all.add(g);
                }
            }
        }
        Collected out = new Collected();
        out.all.addAll(all);
        out.lineOf = lineOf;
        return out;
    }

    /** Cotas automaticas: las de los espacios entre postes y, en todos los diseños, las medidas exteriores. */
    public static List<Gap> compute(ProjectModel m) {
        // Cubo / cajon: cotas de la cara en turno (delantera o trasera, ver CubeBox.useFace): luces del interior
        // dibujado con el pincel, la luz de 1/8" entre puerta y marco y las medidas exteriores.
        if (regularPolygon(m)) {
            // Hexagono y octagono: solo las medidas de afuera, la medida por dentro del marco entre sus caras internas
            // mas alejadas y el largo de una arista (las luces entre postes se agregan a mano en el editor).
            List<Gap> poly = new ArrayList<>();
            addExteriorGaps(m, poly);
            addPolygonInnerGaps(m, poly);
            Gap eg = polygonEdgeGap(m, defaultPolygonEdge(m));
            if (eg != null) poly.add(eg);
            return poly;
        }
        if (DoorLeaves.on(m)) {
            // Marco con puertas: las luces del relleno de la primera hoja (la otra es igual, en espejo) y las
            // medidas exteriores del marco principal.
            List<Gap> door = doorGaps(m, false);
            addExteriorGaps(m, door);
            return door;
        }
        List<Gap> result = computeInterior(m);
        Gap dg = cubeDoorGap(m);
        if (dg != null) result.add(dg);
        addDiagonalGaps(m, result);
        addExteriorGaps(m, result);
        return result;
    }

    /**
     * Luces del relleno dentro de las hojas de la puerta: cada hoja se mide como si fuera el marco (su hueco) y las
     * cotas se llevan a su lugar. cand = todas las posibles (editor) de las dos hojas; si no, las de la primera hoja.
     */
    private static List<Gap> doorGaps(ProjectModel m, boolean cand) {
        List<Gap> out = new ArrayList<>();
        int n = cand ? DoorLeaves.count(m) : Math.min(1, DoorLeaves.count(m));
        for (int j = 0; j < n; j++) {
            ProjectModel v = DoorLeaves.leafView(m, j);
            if (v == null) continue;
            List<Gap> g;
            if (cand) {
                g = computeCandidates(v);
            } else {
                g = computeInterior(v);
                addDiagonalGaps(v, g);
            }
            double[] r = DoorLeaves.leafRect(m, j);
            for (Gap x : g) {
                x.shift(r[0], r[1], j * 100000);
                out.add(x);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------
    // Hexagono y octagono: medidas por dentro del marco y aristas
    // ------------------------------------------------------------------

    /** Hexagono u octagono regular (con sus piezas del marco ya calculadas). */
    public static boolean regularPolygon(ProjectModel m) {
        return m != null && (m.shape == ProjectModel.ShapeType.HEXAGON || m.shape == ProjectModel.ShapeType.OCTAGON)
                && m.outerSegments != null && !m.outerSegments.isEmpty();
    }

    /**
     * Medidas por dentro del marco: de la cara interna mas a la izquierda a la mas a la derecha (arriba del dibujo)
     * y de la de abajo a la de arriba (a la izquierda). Con punta (esquina) se mide desde la esquina interna.
     */
    private static void addPolygonInnerGaps(ProjectModel m, List<Gap> out) {
        List<double[]> pts = new ArrayList<>();
        for (ProjectModel.CutPiece seg : m.outerSegments) {
            if (seg.contour2D == null || seg.contour2D.length < 4) continue;
            pts.add(seg.contour2D[2]);
            pts.add(seg.contour2D[3]);
        }
        if (pts.size() < 3) return;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (double[] p : pts) {
            minX = Math.min(minX, p[0]);
            maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]);
            maxY = Math.max(maxY, p[1]);
        }
        if (maxX - minX > 0.5) {
            Gap g = Gap.exteriorGap(minX, 0, maxX, 0, 0);
            g.p1y = meanAt(pts, minX, true);
            g.p2y = meanAt(pts, maxX, true);
            g.sizeCm = maxX - minX;
            g.special = 1;
            out.add(g);
        }
        if (maxY - minY > 0.5) {
            Gap g = Gap.exteriorGap(0, minY, 0, maxY, 2);
            g.p1x = meanAt(pts, minY, false);
            g.p2x = meanAt(pts, maxY, false);
            g.sizeCm = maxY - minY;
            g.special = 1;
            out.add(g);
        }
    }

    /** Promedio de la otra coordenada de los puntos que llegan a ese extremo (x si byX, y si no). */
    private static double meanAt(List<double[]> pts, double v, boolean byX) {
        double sum = 0.0;
        int n = 0;
        for (double[] p : pts) {
            double c = byX ? p[0] : p[1];
            if (Math.abs(c - v) > 0.01) continue;
            sum += byX ? p[1] : p[0];
            n++;
        }
        return n == 0 ? 0.0 : sum / n;
    }

    /** Arista que lleva su cota de inicio: la de arriba a la derecha (la mas cercana a 45°). */
    private static int defaultPolygonEdge(ProjectModel m) {
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < m.outerSegments.size(); i++) {
            double[][] c = m.outerSegments.get(i).contour2D;
            if (c == null || c.length < 4) continue;
            double mx = (c[0][0] + c[1][0]) / 2.0;
            double my = (c[0][1] + c[1][1]) / 2.0;
            double ang = Math.toDegrees(Math.atan2(my, mx));
            if (ang <= 1.0 || ang >= 89.0) continue;
            double d = Math.abs(ang - 45.0);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    /** Cota del largo de la arista exterior de una pieza del marco del hexagono / octagono; null si no aplica. */
    public static Gap polygonEdgeGap(ProjectModel m, int segIndex) {
        if (!regularPolygon(m) || segIndex < 0 || segIndex >= m.outerSegments.size()) return null;
        double[][] c = m.outerSegments.get(segIndex).contour2D;
        if (c == null || c.length < 4) return null;
        double len = Math.hypot(c[1][0] - c[0][0], c[1][1] - c[0][1]);
        double mx = (c[0][0] + c[1][0]) / 2.0;
        double my = (c[0][1] + c[1][1]) / 2.0;
        double ml = Math.hypot(mx, my);
        if (len < 0.5 || ml < 1e-6) return null;
        Gap g = new Gap();
        g.special = 2;
        g.p1x = c[0][0];
        g.p1y = c[0][1];
        g.p2x = c[1][0];
        g.p2y = c[1][1];
        // Se saca hacia afuera del marco (perpendicular a la arista).
        g.ux = mx / ml;
        g.uy = my / ml;
        g.nx = (c[1][0] - c[0][0]) / len;
        g.ny = (c[1][1] - c[0][1]) / len;
        g.sgn = 1.0;
        g.sizeCm = len;
        g.overlapCm = len;
        g.aId = -9000 - segIndex;
        g.bId = -9000;
        g.bucket = -9;
        g.extSide = Math.abs(g.uy) >= Math.abs(g.ux) ? (g.uy > 0 ? 0 : 1) : (g.ux < 0 ? 2 : 3);
        double s0 = mx * g.ux + my * g.uy;
        g.sLo = s0;
        g.sHi = s0;
        g.sCur = s0;
        return g;
    }

    /** Pieza del marco del hexagono / octagono que se toco (cm); -1 si ninguna. */
    public static int polygonEdgeAt(ProjectModel m, double x, double y, double tolCm) {
        if (!regularPolygon(m)) return -1;
        int best = -1;
        double bestD = tolCm;
        for (int i = 0; i < m.outerSegments.size(); i++) {
            double[][] c = m.outerSegments.get(i).contour2D;
            if (c == null || c.length < 3) continue;
            double d = distToPoly(c, x, y);
            if (d <= bestD) {
                bestD = d;
                best = i;
                if (d <= 0.0) break;
            }
        }
        return best;
    }

    private static double distToPoly(double[][] poly, double x, double y) {
        boolean inside = false;
        double best = Double.MAX_VALUE;
        for (int i = 0, j = poly.length - 1; i < poly.length; j = i++) {
            double xi = poly[i][0], yi = poly[i][1], xj = poly[j][0], yj = poly[j][1];
            if (((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / (yj - yi) + xi)) inside = !inside;
            double dx = xj - xi, dy = yj - yi;
            double l2 = dx * dx + dy * dy;
            double t = l2 < 1e-9 ? 0.0 : Math.max(0.0, Math.min(1.0, ((x - xi) * dx + (y - yi) * dy) / l2));
            best = Math.min(best, Math.hypot(x - (xi + t * dx), y - (yi + t * dy)));
        }
        return inside ? 0.0 : best;
    }

    /**
     * Hueco donde se miden las puntas de las diagonales {minX, minY, maxX, maxY}: el de la cara del cubo en turno o
     * el interior del marco rectangular; null en los demas marcos.
     */
    private static double[] diagWall(ProjectModel m) {
        if (m == null) return null;
        if (m.shape.isCube()) return m.cubeWall;
        if (m.shape.isCustomPoly() || isCirclePizza(m)) return null;
        if (!m.shape.isBoxShape()) return null;
        double hw = m.innerWidthCm / 2.0;
        double hh = m.innerHeightCm / 2.0;
        if (hw <= 0.5 || hh <= 0.5) return null;
        return new double[]{-hw, -hh, hw, hh};
    }

    /** Postes del interior que van en diagonal (ni parados ni acostados). */
    private static List<ProjectModel.CutPiece> diagonalPieces(ProjectModel m) {
        List<ProjectModel.CutPiece> out = new ArrayList<>();
        if (m == null || m.innerSegments == null) return out;
        for (ProjectModel.CutPiece p : m.innerSegments) {
            if (p.solera || p.noGap) continue;
            double dx = p.x2 - p.x1;
            double dy = p.y2 - p.y1;
            double l = Math.hypot(dx, dy);
            if (l < 2.0) continue;
            if (Math.abs(dx) / l < 0.08 || Math.abs(dy) / l < 0.08) continue;
            out.add(p);
        }
        return out;
    }

    /** Medio ancho (cara) de una pieza del interior. */
    private static double halfOf(ProjectModel m, ProjectModel.CutPiece p) {
        double f = 0.0;
        try {
            f = m.faceOf(p);
        } catch (RuntimeException ignored) {
            f = 0.0;
        }
        if (!(f > 0.0)) f = p.widthCm;
        return Math.max(0.15, f / 2.0);
    }

    /**
     * Donde topa una punta de una diagonal: {vertical(1)/horizontal(0), coordenada de la cara donde topa (x si es
     * vertical, y si es horizontal)}; null si no topa con el marco ni con un poste parado o acostado.
     */
    private static double[] supportAt(ProjectModel m, double[] w, ProjectModel.CutPiece diag, double ex, double ey,
                                      double ox, double oy) {
        double tol = 1.2;
        // Cara del marco (por dentro).
        if (Math.abs(ex - w[0]) <= tol) return new double[]{1, w[0]};
        if (Math.abs(ex - w[2]) <= tol) return new double[]{1, w[2]};
        if (Math.abs(ey - w[1]) <= tol) return new double[]{0, w[1]};
        if (Math.abs(ey - w[3]) <= tol) return new double[]{0, w[3]};
        // Un poste parado o acostado: la cara del poste que da hacia la diagonal (ox, oy = hacia donde sale la punta).
        double[] best = null;
        double bestD = Double.MAX_VALUE;
        for (ProjectModel.CutPiece q : m.innerSegments) {
            if (q == diag || q.solera || q.noGap) continue;
            double dx = q.x2 - q.x1;
            double dy = q.y2 - q.y1;
            double l = Math.hypot(dx, dy);
            if (l < 1.0) continue;
            double hq = halfOf(m, q);
            if (Math.abs(dx) / l < 0.08) {
                double qx = (q.x1 + q.x2) / 2.0;
                double lo = Math.min(q.y1, q.y2) - tol, hi = Math.max(q.y1, q.y2) + tol;
                if (ey < lo || ey > hi) continue;
                double d = Math.abs(ex - qx);
                if (d > hq + tol || d >= bestD) continue;
                // Cara del poste del lado de la diagonal (la punta sale hacia el poste).
                double face = ox > 0 ? qx - hq : qx + hq;
                bestD = d;
                best = new double[]{1, face};
            } else if (Math.abs(dy) / l < 0.08) {
                double qy = (q.y1 + q.y2) / 2.0;
                double lo = Math.min(q.x1, q.x2) - tol, hi = Math.max(q.x1, q.x2) + tol;
                if (ex < lo || ex > hi) continue;
                double d = Math.abs(ey - qy);
                if (d > hq + tol || d >= bestD) continue;
                double face = oy > 0 ? qy - hq : qy + hq;
                bestD = d;
                best = new double[]{0, face};
            }
        }
        return best;
    }

    /**
     * La cota de una diagonal: por cada punta, si topa con una cara parada (marco o poste) su ALTURA = de la cara de
     * adentro del marco de abajo a la cara de abajo de la diagonal, medida sobre esa cara; si topa con una cara
     * acostada su DISTANCIA = de la cara de adentro del marco izquierdo a la cara izquierda de la diagonal, medida
     * sobre esa cara. Las alturas se dibujan a la derecha del marco y las distancias abajo. null si ninguna punta se
     * puede medir.
     */
    private static Gap diagGap(ProjectModel m, double[] w, ProjectModel.CutPiece p) {
        double ax = p.x1, ay = p.y1, bx = p.x2, by = p.y2;
        if (ax > bx) {
            double t = ax; ax = bx; bx = t;
            t = ay; ay = by; by = t;
        }
        double len = Math.hypot(bx - ax, by - ay);
        if (len < 1e-6) return null;
        double ux = (bx - ax) / len, uy = (by - ay) / len; // ux > 0
        double h = halfOf(m, p);
        // Cara de abajo (normal hacia abajo) y cara izquierda (normal hacia la izquierda) de la diagonal.
        double dnx = uy, dny = -ux;                       // dny < 0
        double lnx = uy > 0 ? -uy : uy, lny = uy > 0 ? ux : -ux; // lnx < 0
        List<double[]> parts = new ArrayList<>();
        for (int end = 0; end < 2; end++) {
            double ex = end == 0 ? ax : bx;
            double ey = end == 0 ? ay : by;
            double ox = end == 0 ? -ux : ux;
            double oy = end == 0 ? -uy : uy;
            double[] sup = supportAt(m, w, p, ex, ey, ox, oy);
            if (sup == null) continue;
            double[] part = null;
            if (sup[0] == 1) {
                double fx = sup[1];
                double px0 = ex + dnx * h, py0 = ey + dny * h;
                double yl = py0 + (fx - px0) * uy / ux;
                double v = yl - w[1];
                if (v >= 0.3) part = new double[]{DIAG_ALT, end, 3, fx, w[1], fx, yl, v};
            }
            if (part == null && Math.abs(uy) > 1e-6) {
                double fy = sup[0] == 0 ? sup[1] : (oy < 0 ? w[1] : w[3]);
                double px0 = ex + lnx * h, py0 = ey + lny * h;
                double xl = px0 + (fy - py0) * ux / uy;
                double v = xl - w[0];
                boolean top = fy > (w[1] + w[3]) / 2.0;
                if (v >= 0.3 && sup[0] == 0) part = new double[]{DIAG_DIST, end, top ? 0 : 1, w[0], fy, xl, fy, v};
            }
            if (part != null) parts.add(part);
        }
        if (parts.isEmpty()) return null;
        Gap g = new Gap();
        g.diag = 1;
        g.diagParts = parts.toArray(new double[0][]);
        g.diagKx = (ax + bx) / 2.0;
        g.diagKy = (ay + by) / 2.0;
        double[] f = g.diagParts[0];
        g.extSide = (int) f[2];
        g.p1x = f[3];
        g.p1y = f[4];
        g.p2x = f[5];
        g.p2y = f[6];
        g.sizeCm = f[7];
        g.overlapCm = f[7];
        g.sgn = 1.0;
        g.bucket = -7;
        g.aId = -7000;
        g.bId = -7000;
        return g;
    }

    /** Cotas automaticas de las diagonales: una por cada diagonal (con sus dos puntas), sin repetir medidas iguales. */
    private static void addDiagonalGaps(ProjectModel m, List<Gap> out) {
        double[] w = diagWall(m);
        if (w == null) return;
        List<Gap> mine = new ArrayList<>();
        for (ProjectModel.CutPiece p : diagonalPieces(m)) {
            Gap g = diagGap(m, w, p);
            if (g == null) continue;
            boolean dup = false;
            for (Gap o : mine) {
                if (o.diagParts.length != g.diagParts.length) continue;
                boolean same = true;
                for (int k = 0; k < g.diagParts.length && same; k++) {
                    double[] a = o.diagParts[k], b = g.diagParts[k];
                    same = a[0] == b[0] && a[1] == b[1] && Math.abs(a[7] - b[7]) <= SIZE_TOL_CM;
                }
                if (same) {
                    dup = true;
                    break;
                }
            }
            if (!dup && mine.size() < 8) mine.add(g);
        }
        out.addAll(mine);
    }

    /**
     * Editor de cotas: la cota de la diagonal que se toco (cerca de cualquiera de sus puntas o en medio), con las
     * medidas de sus dos puntas; null si no se toco una diagonal que se pueda medir.
     */
    public static Gap diagonalAt(ProjectModel m, double x, double y, double tolCm) {
        double[] w = diagWall(m);
        if (w == null) return null;
        Gap best = null;
        double bestD = tolCm;
        for (ProjectModel.CutPiece p : diagonalPieces(m)) {
            double dx = p.x2 - p.x1;
            double dy = p.y2 - p.y1;
            double l2 = dx * dx + dy * dy;
            double t = Math.max(0.0, Math.min(1.0, ((x - p.x1) * dx + (y - p.y1) * dy) / l2));
            double d = Math.hypot(x - (p.x1 + t * dx), y - (p.y1 + t * dy)) - halfOf(m, p);
            if (d > bestD) continue;
            Gap g = diagGap(m, w, p);
            if (g == null) continue;
            bestD = d;
            best = g;
        }
        return best;
    }

    /** Medidas exteriores del diseño: ancho total (abajo) y alto total (a la derecha). */
    private static void addExteriorGaps(ProjectModel m, List<Gap> out) {
        if (m == null) return;
        double[][] bb = exteriorBounds(m);
        double[] body = bb[0];
        double[] all = bb[1];
        if (body[2] - body[0] > 0.5) out.add(exteriorFor(m, 1));
        if (body[3] - body[1] > 0.5) out.add(exteriorFor(m, 3));
        // Con piezas fuera del cuerpo (patas o parrilla del cubo): la altura total va del lado izquierdo.
        if (all[3] - body[3] > 0.5 || body[1] - all[1] > 0.5) out.add(exteriorFor(m, 2));
    }

    /**
     * Cuerpo (sin piezas marcadas aparte: patas y parrilla del cubo) y todo el dibujo: {{minX, minY, maxX, maxY},
     * {minX, minY, maxX, maxY}}. Sin piezas con contorno: el marco segun sus medidas.
     */
    private static double[][] exteriorBounds(ProjectModel m) {
        double[] body = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        double[] all = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        boolean any = false;
        if (m.outerSegments != null) {
            for (ProjectModel.CutPiece seg : m.outerSegments) {
                if (seg.contour2D == null) continue;
                for (double[] pt : seg.contour2D) {
                    grow(all, pt);
                    if (seg.noGap) continue;
                    any = true;
                    grow(body, pt);
                }
            }
        }
        if (!any) {
            double w = Math.max(10.0, m.widthCm + (m.isOuterMeasure ? 0.0 : 2.0 * m.frameFaceCm));
            double h = Math.max(10.0, m.heightCm + (m.isOuterMeasure ? 0.0 : 2.0 * m.frameFaceCm));
            body = new double[]{-w / 2.0, -h / 2.0, w / 2.0, h / 2.0};
            all = body.clone();
        }
        return new double[][]{body, all};
    }

    private static void grow(double[] b, double[] pt) {
        b[0] = Math.min(b[0], pt[0]);
        b[1] = Math.min(b[1], pt[1]);
        b[2] = Math.max(b[2], pt[0]);
        b[3] = Math.max(b[3], pt[1]);
    }

    /**
     * Cota exterior de un lado (0 = arriba, 1 = abajo: ancho del marco; 3 = derecha: alto del marco; 2 = izquierda:
     * alto total con patas / parrilla, o el alto del marco si no hay nada aparte). Las de ancho se ponen afuera de todo
     * el dibujo para no cruzar patas ni parrilla.
     */
    public static Gap exteriorFor(ProjectModel m, int side) {
        double[][] bb = exteriorBounds(m);
        double[] b = bb[0];
        double[] a = bb[1];
        switch (side) {
            case 0: return Gap.exteriorGap(b[0], a[1], b[2], a[3], 0);
            case 1: return Gap.exteriorGap(b[0], a[1], b[2], a[3], 1);
            case 2: return Gap.exteriorGap(Math.min(a[0], b[0]), a[1], b[2], a[3], 2);
            default: return Gap.exteriorGap(b[0], b[1], b[2], b[3], 3);
        }
    }

    /** Marco circular con relleno radial tipo pizza. */
    private static boolean isCirclePizza(ProjectModel m) {
        return m != null && m.shape == ProjectModel.ShapeType.CIRCLE
                && m.infillType == ProjectModel.InfillType.PIZZA_RADIAL;
    }

    /**
     * Marco circular tipo pizza: luz entre postes vecinos en su parte mas separada, es decir, donde los postes tocan
     * el perimetro del marco (de la cara de un poste a la cara del otro, sobre el aro).
     */
    private static List<Gap> radialGaps(ProjectModel m) {
        List<Gap> out = new ArrayList<>();
        if (m.innerSegments == null) return out;
        List<double[]> rays = new ArrayList<>();
        for (ProjectModel.CutPiece p : m.innerSegments) {
            if (p.solera) continue;
            double d1 = Math.hypot(p.x1, p.y1);
            double d2 = Math.hypot(p.x2, p.y2);
            double ex = (d2 >= d1) ? p.x2 : p.x1;
            double ey = (d2 >= d1) ? p.y2 : p.y1;
            double r = Math.max(d1, d2);
            if (r < 1.0) continue;
            rays.add(new double[]{Math.atan2(ey, ex), r, Math.max(0.25, m.faceOf(p) / 2.0)});
        }
        java.util.Collections.sort(rays, (a, b) -> Double.compare(a[0], b[0]));
        int n = rays.size();
        if (n < 2) return out;
        for (int i = 0; i < n; i++) {
            double[] a = rays.get(i);
            double[] b = rays.get((i + 1) % n);
            double da = b[0] - a[0];
            if (i == n - 1) da += 2.0 * Math.PI;
            if (da <= 1e-6 || da >= Math.PI - 1e-6) continue;
            double r = Math.min(a[1], b[1]);
            double angA = a[0] + Math.asin(Math.min(1.0, a[2] / r));
            double angB = a[0] + da - Math.asin(Math.min(1.0, b[2] / r));
            if (angB - angA <= 1e-6) continue;
            Gap g = new Gap();
            g.p1x = r * Math.cos(angA);
            g.p1y = r * Math.sin(angA);
            g.p2x = r * Math.cos(angB);
            g.p2y = r * Math.sin(angB);
            g.sizeCm = Math.hypot(g.p2x - g.p1x, g.p2y - g.p1y);
            if (g.sizeCm < MIN_GAP_CM) continue;
            double mid = (angA + angB) / 2.0;
            g.ux = Math.cos(mid);
            g.uy = Math.sin(mid);
            g.nx = -g.uy;
            g.ny = g.ux;
            double proj = (g.p2x - g.p1x) * g.nx + (g.p2y - g.p1y) * g.ny;
            g.sgn = (proj >= 0) ? 1.0 : -1.0;
            g.overlapCm = 0.0;
            g.centerToCenter = false;
            g.aId = -2000 - i;
            g.bId = -3000 - i;
            g.aWall = false;
            g.bWall = false;
            g.bucket = -2;
            double sMid = ((g.p1x + g.p2x) / 2.0) * g.ux + ((g.p1y + g.p2y) / 2.0) * g.uy;
            g.sLo = sMid;
            g.sHi = sMid;
            g.sCur = sMid;
            double o1 = g.p1x * g.nx + g.p1y * g.ny;
            double o2 = g.p2x * g.nx + g.p2y * g.ny;
            g.oLo = Math.min(o1, o2);
            g.oHi = Math.max(o1, o2);
            g.aHalf = a[2];
            g.bHalf = b[2];
            out.add(g);
        }
        return out;
    }

    private static List<Gap> computeInterior(ProjectModel m) {
        if (isCirclePizza(m)) {
            // Una cota por cada medida distinta (si todas las rebanadas son iguales, una sola).
            List<Gap> out = new ArrayList<>();
            for (Gap g : radialGaps(m)) {
                boolean dup = false;
                for (Gap o : out) {
                    if (Math.abs(o.sizeCm - g.sizeCm) <= SIZE_TOL_CM) dup = true;
                }
                if (!dup) out.add(g);
            }
            return out;
        }
        List<Gap> result = new ArrayList<>();
        Collected col = collect(m);
        if (col == null || col.all.isEmpty()) return result;
        List<Gap> all = col.all;
        int[] lineOf = col.lineOf;


        // Tramos: espacios del mismo tamano y orientacion que comparten un poste (no un muro).
        int[] parent = new int[all.size()];
        for (int i = 0; i < parent.length; i++) parent[i] = i;
        for (int i = 0; i < all.size(); i++) {
            for (int j = i + 1; j < all.size(); j++) {
                Gap a = all.get(i);
                Gap b = all.get(j);
                if (a.bucket != b.bucket) continue;
                if (Math.abs(a.sizeCm - b.sizeCm) > SIZE_TOL_CM) continue;
                boolean share = (!a.aWall && ((!b.aWall && find(lineOf, a.aId) == find(lineOf, b.aId))
                        || (!b.bWall && find(lineOf, a.aId) == find(lineOf, b.bId))))
                        || (!a.bWall && ((!b.aWall && find(lineOf, a.bId) == find(lineOf, b.aId))
                        || (!b.bWall && find(lineOf, a.bId) == find(lineOf, b.bId))));
                if (share) union(parent, i, j);
            }
        }

        boolean[] done = new boolean[all.size()];
        for (int i = 0; i < all.size(); i++) {
            int root = find(parent, i);
            if (done[root]) continue;
            done[root] = true;
            int best = -1;
            for (int j = 0; j < all.size(); j++) {
                if (find(parent, j) != root) continue;
                if (best < 0 || all.get(j).overlapCm > all.get(best).overlapCm + 1e-9) best = j;
            }
            result.add(all.get(best));

            // Espacios no cuadrados (postes inclinados) y varios iguales: uno lleva la cota en diagonal (la de arriba)
            // y otro la lleva en vertical (u horizontal si los postes estan casi parados y en vertical no se puede).
            Gap bg = all.get(best);
            if (Math.abs(bg.ux) > 0.08 && Math.abs(bg.uy) > 0.08) {
                List<Integer> others = new ArrayList<>();
                for (int j = 0; j < all.size(); j++) {
                    if (j != best && find(parent, j) == root) others.add(j);
                }
                java.util.Collections.sort(others, (x, y) -> Double.compare(all.get(y).overlapCm, all.get(x).overlapCm));
                Gap axisGap = null;
                for (int pass = 0; pass < 2 && axisGap == null; pass++) {
                    for (int j : others) {
                        axisGap = all.get(j).axisAligned(pass == 0);
                        if (axisGap != null) break;
                    }
                }
                if (axisGap != null) result.add(axisGap);
            }
        }
        spreadOut(result);
        return result;
    }

    private static final double[] SLIDE_FRACTIONS = {0.28, 0.72, 0.5, 0.15, 0.85};
    private static final double MIN_MID_DIST_CM = 11.0;

    /** Desliza cada cota a lo largo de su espacio para que no se crucen ni se encimen sus textos. */
    private static void spreadOut(List<Gap> gaps) {
        List<Gap> placed = new ArrayList<>();
        for (Gap g : gaps) {
            double bestScore = -1.0;
            double bestShift = 0.0;
            for (double f : SLIDE_FRACTIONS) {
                double target = g.sLo + f * (g.sHi - g.sLo);
                double shift = target - g.sCur;
                double a1x = g.p1x + g.ux * shift, a1y = g.p1y + g.uy * shift;
                double a2x = g.p2x + g.ux * shift, a2y = g.p2y + g.uy * shift;
                double mx = (a1x + a2x) / 2.0, my = (a1y + a2y) / 2.0;
                boolean conflict = false;
                double minDist = 1e9;
                for (Gap o : placed) {
                    double omx = (o.p1x + o.p2x) / 2.0, omy = (o.p1y + o.p2y) / 2.0;
                    double d = Math.hypot(mx - omx, my - omy);
                    minDist = Math.min(minDist, d);
                    if (d < MIN_MID_DIST_CM || segmentsCross(a1x, a1y, a2x, a2y, o.p1x, o.p1y, o.p2x, o.p2y)) {
                        conflict = true;
                    }
                }
                if (!conflict) {
                    bestShift = shift;
                    bestScore = 1e9;
                    break;
                }
                if (minDist > bestScore) {
                    bestScore = minDist;
                    bestShift = shift;
                }
            }
            g.p1x += g.ux * bestShift;
            g.p1y += g.uy * bestShift;
            g.p2x += g.ux * bestShift;
            g.p2y += g.uy * bestShift;
            g.sCur += bestShift;
            placed.add(g);
        }
    }

    private static boolean segmentsCross(double ax, double ay, double bx, double by,
                                         double cx, double cy, double dx, double dy) {
        double d1 = cross(cx - ax, cy - ay, bx - ax, by - ay);
        double d2 = cross(dx - ax, dy - ay, bx - ax, by - ay);
        double d3 = cross(ax - cx, ay - cy, dx - cx, dy - cy);
        double d4 = cross(bx - cx, by - cy, dx - cx, dy - cy);
        return (d1 * d2 < 0) && (d3 * d4 < 0);
    }

    private static double cross(double x1, double y1, double x2, double y2) {
        return x1 * y2 - y1 * x2;
    }

    private static void setDir(Elem e, double ux, double uy) {
        if (uy < 0 || (Math.abs(uy) < 1e-12 && ux < 0)) {
            ux = -ux;
            uy = -uy;
        }
        e.ux = ux;
        e.uy = uy;
        e.theta = Math.atan2(uy, ux);
        if (e.theta < 0) e.theta += Math.PI;
        if (e.theta >= Math.PI - 1e-12) e.theta = 0.0;
    }

    /** Muros interiores del marco: {cx, cy, ux, uy, x1, y1, x2, y2}. */
    private static List<double[]> wallDefinitions(ProjectModel m) {
        List<double[]> out = new ArrayList<>();
        if (m.shape.isCube()) {
            // Cubo: el hueco de la cara en turno (el de adentro de la puerta, o el de la pared de atras).
            double[] b = m.cubeWall;
            if (b == null) return out;
            out.add(new double[]{b[0], (b[1] + b[3]) / 2.0, 0, 1, b[0], b[1], b[0], b[3]});
            out.add(new double[]{b[2], (b[1] + b[3]) / 2.0, 0, 1, b[2], b[1], b[2], b[3]});
            out.add(new double[]{(b[0] + b[2]) / 2.0, b[1], 1, 0, b[0], b[1], b[2], b[1]});
            out.add(new double[]{(b[0] + b[2]) / 2.0, b[3], 1, 0, b[0], b[3], b[2], b[3]});
            return out;
        }
        boolean door = (m.shape == ProjectModel.ShapeType.DOOR3) && m.infillType != ProjectModel.InfillType.CUSTOM_BRUSH;
        boolean box = m.shape.isBoxShape()
                || m.infillType == ProjectModel.InfillType.CUSTOM_BRUSH;
        if (m.shape.isCustomPoly() && !m.shapeStraightWalls.isEmpty()) {
            // Arco / esquinas redondeadas / pasamanos: solo las paredes RECTAS del marco cuentan como pared.
            for (double[] w : m.shapeStraightWalls) {
                double dx = w[2] - w[0];
                double dy = w[3] - w[1];
                double l = Math.hypot(dx, dy);
                if (l < 1e-6) continue;
                out.add(new double[]{(w[0] + w[2]) / 2.0, (w[1] + w[3]) / 2.0, dx / l, dy / l, w[0], w[1], w[2], w[3]});
            }
            return out;
        }
        if (box) {
            double hw = m.innerWidthCm / 2.0;
            double hh = m.innerHeightCm / 2.0;
            out.add(new double[]{-hw, 0, 0, 1, -hw, -hh, -hw, hh});
            out.add(new double[]{hw, 0, 0, 1, hw, -hh, hw, hh});
            if (!door) out.add(new double[]{0, -hh, 1, 0, -hw, -hh, hw, -hh}); // la puerta no tiene pieza abajo
            out.add(new double[]{0, hh, 1, 0, -hw, hh, hw, hh});
        } else {
            int n = m.shape.sides;
            double apothem = Math.max(1.0, m.innerWidthCm / 2.0);
            double startAngle = (n == 6) ? 0.0 : (Math.PI / n);
            double halfLen = apothem * Math.tan(Math.PI / n);
            for (int i = 0; i < n; i++) {
                double al = startAngle + Math.PI / n + i * (2.0 * Math.PI / n);
                double cx = apothem * Math.cos(al);
                double cy = apothem * Math.sin(al);
                double ux = -Math.sin(al);
                double uy = Math.cos(al);
                out.add(new double[]{cx, cy, ux, uy,
                        cx - ux * halfLen, cy - uy * halfLen, cx + ux * halfLen, cy + uy * halfLen});
            }
        }
        return out;
    }

    private static int find(int[] p, int x) {
        while (p[x] != x) {
            p[x] = p[p[x]];
            x = p[x];
        }
        return x;
    }

    private static void union(int[] p, int a, int b) {
        int ra = find(p, a);
        int rb = find(p, b);
        if (ra != rb) p[rb] = ra;
    }
}
