package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Marco cuadrado / rectangular con puertas (ProjectModel.doorCount = 1 o 2).
 *
 * El marco de siempre queda como marco principal (4 lados). Por dentro van las hojas, cada una con su propio marco
 * (marco secundario, del material de la puerta), con 1/8" de luz contra el marco principal y entre las dos hojas.
 * Con dos puertas, la de la izquierda abre a la izquierda y la de la derecha a la derecha.
 *
 * El relleno (la plantilla y lo dibujado con el pincel) va dentro de cada hoja: se arma como si el hueco fuera la hoja
 * y la segunda hoja lleva el mismo diseño en espejo. Lo dibujado con el pincel sobre cualquiera de las dos hojas sale
 * en las dos (en espejo). La base de la chapa corta el relleno solo en la hoja que lleva la chapa.
 *
 * Coordenadas como el marco: centro del marco en (0, 0), x a la derecha, y hacia arriba (cm).
 */
final class DoorLeaves {

    private DoorLeaves() {
    }

    /** Luz entre la hoja y el marco, y entre las dos hojas: 1/8". */
    static final double GAP_CM = 0.3175;

    /** El marco lleva puertas (solo el cuadrado / rectangular). */
    static boolean on(ProjectModel m) {
        return m != null && m.shape == ProjectModel.ShapeType.RECTANGLE && m.doorCount > 0;
    }

    /** Cuantas hojas (0 = sin puerta). */
    static int count(ProjectModel m) {
        return on(m) ? Math.max(1, Math.min(2, m.doorCount)) : 0;
    }

    static double faceCm(ProjectModel m) {
        return Math.max(0.3, m.doorSpec().faceCm);
    }

    static double depthCm(ProjectModel m) {
        return Math.max(0.3, m.doorSpec().depthCm);
    }

    /** Hoja j (0 = izquierda): {centro x, centro y, ancho, alto} por fuera de su marco. */
    static double[] leafRect(ProjectModel m, int j) {
        int n = Math.max(1, count(m));
        double W = m.innerWidthCm;
        double H = m.innerHeightCm;
        double lw = Math.max(2.0, (W - (n + 1) * GAP_CM) / n);
        double lh = Math.max(2.0, H - 2.0 * GAP_CM);
        double cx = -W / 2.0 + GAP_CM + lw / 2.0 + j * (lw + GAP_CM);
        return new double[]{cx, 0.0, lw, lh};
    }

    /** La segunda hoja de la puerta doble lleva el diseño en espejo. */
    static boolean mirrored(ProjectModel m, int j) {
        return count(m) == 2 && j == 1;
    }

    /**
     * Arma las hojas: su marco (en outerSegments, con su renglon en la lista), sus bisagras y chapa, y su relleno
     * (en innerSegments, con el contorno ya cortado). Se llama con el marco principal ya armado (sin relleno).
     */
    static void build(ProjectModel m) {
        int n = count(m);
        if (n == 0) return;
        ProjectModel.MatSpec ds = m.doorSpec();
        for (int j = 0; j < n; j++) addLeafFrame(m, j, ds);
        // Bisagras y chapa de cada hoja (la base de la chapa corta el relleno de su hoja).
        Hardware.compute(m);

        double mainW = m.innerWidthCm;
        double mainH = m.innerHeightCm;
        double fd = faceCm(m);
        List<ProjectModel.CustomStroke> saved = new ArrayList<>(m.customStrokes);
        List<ProjectModel.CutPiece> savedSeg = new ArrayList<>(m.innerSegments);
        List<ProjectModel.CustomStroke> local = localStrokes(m, saved);
        List<ProjectModel.CutPiece> all = new ArrayList<>();
        double gap = m.clearSpacingCm;
        String adv = m.spacingAdvisory;
        int cap = m.maxAllowedCopiesForActiveStroke;
        // Medidas de las hojas (con el hueco del marco principal; adentro se cambia al hueco de cada hoja).
        double[][] rects = new double[n][];
        for (int j = 0; j < n; j++) rects[j] = leafRect(m, j);
        try {
            for (int j = 0; j < n; j++) {
                double[] r = rects[j];
                double pw = Math.max(1.0, r[2] - 2.0 * fd);
                double ph = Math.max(1.0, r[3] - 2.0 * fd);
                boolean mir = mirrored(m, j);
                m.innerSegments.clear();
                m.innerWidthCm = pw;
                m.innerHeightCm = ph;
                int rows0 = m.cutList.size();
                // 1. Plantilla dentro de la hoja.
                GeometryEngine.buildRectInfill(m);
                // 2. Postes de la plantilla que se borraron uno por uno (se borran solo en la hoja donde se tocaron).
                removeDeleted(m, r, mir);
                // 3. Lo dibujado con el pincel (en coordenadas de la hoja).
                m.customStrokes.clear();
                m.customStrokes.addAll(local);
                GeometryEngine.appendCustomStrokes(m, pw, ph);
                m.customStrokes.clear();
                m.customStrokes.addAll(saved);
                if (j == 0) {
                    gap = m.clearSpacingCm;
                    adv = m.spacingAdvisory;
                    cap = m.maxAllowedCopiesForActiveStroke;
                }
                // 4. La base de la chapa corta el relleno de su hoja.
                Hardware.Data hd = j == 0 ? m.hwData : m.hwData2;
                double[] plate = Hardware.plateRect(hd);
                if (plate != null) Hardware.clipInfillRect(m, toLocalRect(plate, r, mir));
                // 5. Corte ideal de cada pieza contra la hoja y contra las demas piezas.
                MiterGeometry.buildPanelContours(m, m.innerSegments, pw, ph);
                for (ProjectModel.CutPiece p : m.innerSegments) {
                    toWorld(p, r, mir);
                    p.fixedContour = true;
                    p.doorLeaf = j + 1;
                    all.add(p);
                }
                for (int k = rows0; k < m.cutList.size(); k++) m.cutList.get(k).doorLeaf = j + 1;
            }
        } finally {
            m.customStrokes.clear();
            m.customStrokes.addAll(saved);
            m.innerWidthCm = mainW;
            m.innerHeightCm = mainH;
            m.innerSegments.clear();
            m.innerSegments.addAll(savedSeg);
        }
        m.innerSegments.addAll(all);
        m.clearSpacingCm = gap;
        m.spacingAdvisory = adv;
        m.maxAllowedCopiesForActiveStroke = cap;
        String info = String.format(Locale.US, "%s dentro del marco: %s x %s%s, con 1/8\" de luz con el marco%s | Marco de la puerta: %s",
                n == 2 ? "2 puertas" : "Puerta", len(m, leafRect(m, 0)[2]), len(m, leafRect(m, 0)[3]),
                n == 2 ? " cada hoja" : "", n == 2 ? " y entre las hojas (abren una a cada lado)" : "",
                ds.desc == null || ds.desc.isEmpty() ? ds.profileName : ds.desc);
        m.spacingAdvisory = info + (m.spacingAdvisory == null || m.spacingAdvisory.isEmpty() ? "" : "\n" + m.spacingAdvisory);
    }

    private static String len(ProjectModel m, double cm) {
        return LocalizationHelper.formatShortLength(cm, m.unitSystem);
    }

    /** Marco de la hoja j: 4 piezas (a inglete o a tope, como el marco principal). */
    private static void addLeafFrame(ProjectModel m, int j, ProjectModel.MatSpec ds) {
        double[] r = leafRect(m, j);
        double f = Math.max(0.3, ds.faceCm);
        double x0 = r[0] - r[2] / 2.0;
        double x1 = r[0] + r[2] / 2.0;
        double y0 = r[1] - r[3] / 2.0;
        double y1 = r[1] + r[3] / 2.0;
        String who = count(m) == 2 ? "Hoja de la puerta (las 2 iguales)" : "Puerta";
        if (m.frameMitreCut) {
            String c = "Ext. A/B: 45° tubo (45° tronz.)";
            addPiece(m, ds, j, r, r[2], who + ": horizontal | " + c + " | 1/8\" de luz con el marco",
                    x0, y1 - f / 2.0, x1, y1 - f / 2.0,
                    new double[][]{{x0, y1}, {x0 + f, y1 - f}, {x1 - f, y1 - f}, {x1, y1}});
            addPiece(m, ds, j, r, r[2], who + ": horizontal | " + c + " | 1/8\" de luz con el marco",
                    x0, y0 + f / 2.0, x1, y0 + f / 2.0,
                    new double[][]{{x0, y0}, {x1, y0}, {x1 - f, y0 + f}, {x0 + f, y0 + f}});
            addPiece(m, ds, j, r, r[3], who + ": vertical | " + c + " | 1/8\" de luz con el marco",
                    x0 + f / 2.0, y0, x0 + f / 2.0, y1,
                    new double[][]{{x0, y0}, {x0 + f, y0 + f}, {x0 + f, y1 - f}, {x0, y1}});
            addPiece(m, ds, j, r, r[3], who + ": vertical | " + c + " | 1/8\" de luz con el marco",
                    x1 - f / 2.0, y0, x1 - f / 2.0, y1,
                    new double[][]{{x1, y0}, {x1, y1}, {x1 - f, y1 - f}, {x1 - f, y0 + f}});
        } else {
            String c = "Ext. A/B: 90° tubo (0° tronz.)";
            double side = Math.max(1.0, r[3] - 2.0 * f);
            addPiece(m, ds, j, r, r[2], who + ": cabezal | " + c + " | 1/8\" de luz con el marco",
                    x0, y1 - f / 2.0, x1, y1 - f / 2.0,
                    new double[][]{{x0, y1 - f}, {x1, y1 - f}, {x1, y1}, {x0, y1}});
            addPiece(m, ds, j, r, r[2], who + ": cabezal | " + c + " | 1/8\" de luz con el marco",
                    x0, y0 + f / 2.0, x1, y0 + f / 2.0,
                    new double[][]{{x0, y0}, {x1, y0}, {x1, y0 + f}, {x0, y0 + f}});
            addPiece(m, ds, j, r, side, who + ": lateral | " + c + " | 1/8\" de luz con el marco",
                    x0 + f / 2.0, y0 + f, x0 + f / 2.0, y1 - f,
                    new double[][]{{x0, y0 + f}, {x0 + f, y0 + f}, {x0 + f, y1 - f}, {x0, y1 - f}});
            addPiece(m, ds, j, r, side, who + ": lateral | " + c + " | 1/8\" de luz con el marco",
                    x1 - f / 2.0, y0 + f, x1 - f / 2.0, y1 - f,
                    new double[][]{{x1 - f, y0 + f}, {x1, y0 + f}, {x1, y1 - f}, {x1 - f, y1 - f}});
        }
    }

    private static void addPiece(ProjectModel m, ProjectModel.MatSpec ds, int j, double[] r, double len, String desc,
                                 double ax, double ay, double bx, double by, double[][] contour) {
        ProjectModel.CutPiece p = new ProjectModel.CutPiece("Marco", ds.profileName, 1, len, desc, ax, ay, bx, by);
        p.spec = ds;
        // Su numero en el dibujo va hacia adentro de la hoja (afuera esta el del marco principal).
        double mx = (ax + bx) / 2.0;
        double my = (ay + by) / 2.0;
        p.labelPt = new double[]{mx, my, r[0] - mx, r[1] - my};
        p.doorLeaf = j + 1;
        p.contour2D = ccw(contour);
        p.fixedContour = true;
        m.outerSegments.add(p);
        ProjectModel.CutPiece row = new ProjectModel.CutPiece("Marco", ds.profileName, 1, len, desc, 0, 0, 0, 0);
        row.spec = ds;
        row.doorLeaf = j + 1;
        m.cutList.add(row);
    }

    /** Contorno en sentido antihorario (como los del marco). */
    private static double[][] ccw(double[][] p) {
        double a = 0.0;
        for (int i = 0; i < p.length; i++) {
            double[] u = p[i];
            double[] v = p[(i + 1) % p.length];
            a += u[0] * v[1] - v[0] * u[1];
        }
        if (a >= 0.0) return p;
        double[][] o = new double[p.length][];
        for (int i = 0; i < p.length; i++) o[i] = p[p.length - 1 - i];
        return o;
    }

    /** Hoja en la que se dibujo un trazo (por la mitad de sus puntas). */
    private static int leafOf(ProjectModel m, ProjectModel.CustomStroke s) {
        if (count(m) < 2 || s.pointsCm.isEmpty()) return 0;
        double[] a = s.pointsCm.get(0);
        double[] b = s.pointsCm.get(s.pointsCm.size() - 1);
        return (a[0] + b[0]) / 2.0 < 0.0 ? 0 : 1;
    }

    /**
     * Trazos del pincel pasados a coordenadas de la primera hoja (del centro de su hueco): lo dibujado en la segunda
     * hoja se pasa en espejo (asi sale igual en las dos).
     */
    private static List<ProjectModel.CustomStroke> localStrokes(ProjectModel m, List<ProjectModel.CustomStroke> in) {
        List<ProjectModel.CustomStroke> out = new ArrayList<>();
        for (ProjectModel.CustomStroke s : in) {
            int j = leafOf(m, s);
            double[] r = leafRect(m, j);
            boolean mir = mirrored(m, j);
            ProjectModel.CustomStroke t = copyStroke(s);
            for (double[] p : s.pointsCm) {
                double x = p[0] - r[0];
                double y = p[1] - r[1];
                t.pointsCm.add(new double[]{mir ? -x : x, y});
            }
            if (mir) t.angleOffsetDeg = -s.angleOffsetDeg;
            out.add(t);
        }
        return out;
    }

    private static ProjectModel.CustomStroke copyStroke(ProjectModel.CustomStroke s) {
        ProjectModel.CustomStroke t = new ProjectModel.CustomStroke();
        t.spec = s.spec;
        t.altSpec = s.altSpec;
        t.solera = s.solera;
        t.distAdjCm = s.distAdjCm;
        t.copies = s.copies;
        t.angleOffsetDeg = s.angleOffsetDeg;
        t.skippedIndices.addAll(s.skippedIndices);
        t.postMode = s.postMode;
        t.shortLenCm = s.shortLenCm;
        t.altMaterial = s.altMaterial;
        t.cubeFace = s.cubeFace;
        t.skippedPanels = s.skippedPanels;
        t.floorCm = s.floorCm;
        t.stairSide = s.stairSide;
        return t;
    }

    /** Pieza de la hoja (centro del hueco de la hoja en 0, 0) llevada al marco (en espejo si es la segunda hoja). */
    private static void toWorld(ProjectModel.CutPiece p, double[] r, boolean mir) {
        double s = mir ? -1.0 : 1.0;
        p.x1 = r[0] + s * p.x1;
        p.x2 = r[0] + s * p.x2;
        p.y1 = r[1] + p.y1;
        p.y2 = r[1] + p.y2;
        if (mir) {
            p.dirUx = -p.dirUx;
        }
        if (p.contour2D != null) {
            double[][] c = new double[p.contour2D.length][];
            for (int i = 0; i < c.length; i++) {
                double[] q = p.contour2D[mir ? c.length - 1 - i : i];
                c[i] = new double[]{r[0] + s * q[0], r[1] + q[1]};
            }
            p.contour2D = c;
        }
        if (p.labelPt != null) p.labelPt = new double[]{r[0] + s * p.labelPt[0], r[1] + p.labelPt[1]};
        if (p.centerline != null) {
            double[][] c = new double[p.centerline.length][];
            for (int i = 0; i < c.length; i++) c[i] = new double[]{r[0] + s * p.centerline[i][0], r[1] + p.centerline[i][1]};
            p.centerline = c;
        }
    }

    /** Rectangulo {minX, minY, maxX, maxY} del marco pasado a la hoja (deshaciendo el espejo). */
    private static double[] toLocalRect(double[] w, double[] r, boolean mir) {
        double ax = w[0] - r[0];
        double bx = w[2] - r[0];
        if (mir) {
            double t = -ax;
            ax = -bx;
            bx = t;
        }
        return new double[]{ax, w[1] - r[1], bx, w[3] - r[1]};
    }

    /**
     * La hoja j vista como si fuera un marco solo (para las cotas): el hueco de la hoja centrado en (0, 0), su relleno
     * y su marco. null si no hay esa hoja.
     */
    static ProjectModel leafView(ProjectModel m, int j) {
        if (j < 0 || j >= count(m)) return null;
        ProjectModel v = new ProjectModel();
        try {
            for (java.lang.reflect.Field f : ProjectModel.class.getFields()) {
                int mod = f.getModifiers();
                if (java.lang.reflect.Modifier.isStatic(mod) || java.lang.reflect.Modifier.isFinal(mod)) continue;
                f.set(v, f.get(m));
            }
        } catch (IllegalAccessException e) {
            return null;
        }
        double[] r = leafRect(m, j);
        double fd = faceCm(m);
        v.doorCount = 0;
        v.hwData = null;
        v.hwData2 = null;
        v.pdfGaps = null;
        v.innerWidthCm = Math.max(1.0, r[2] - 2.0 * fd);
        v.innerHeightCm = Math.max(1.0, r[3] - 2.0 * fd);
        v.frameFaceCm = fd;
        v.frameDepthCm = depthCm(m);
        v.innerSegments = new ArrayList<>();
        v.outerSegments = new ArrayList<>();
        v.cutList = new ArrayList<>();
        for (ProjectModel.CutPiece p : m.innerSegments) {
            if (p.doorLeaf == j + 1) v.innerSegments.add(moved(p, -r[0], -r[1]));
        }
        for (ProjectModel.CutPiece p : m.outerSegments) {
            if (p.doorLeaf == j + 1) v.outerSegments.add(moved(p, -r[0], -r[1]));
        }
        return v;
    }

    /** Copia de la pieza movida (dx, dy) cm (para medir la hoja aparte). */
    private static ProjectModel.CutPiece moved(ProjectModel.CutPiece p, double dx, double dy) {
        ProjectModel.CutPiece c = new ProjectModel.CutPiece(p.group, p.profileName, p.quantity, p.lengthCm, p.cutAngles,
                p.x1 + dx, p.y1 + dy, p.x2 + dx, p.y2 + dy);
        c.lineId = p.lineId;
        c.widthCm = p.widthCm;
        c.depthCm = p.depthCm;
        c.dirUx = p.dirUx;
        c.dirUy = p.dirUy;
        c.sourceStrokeIndex = p.sourceStrokeIndex;
        c.generatedMemberIndex = p.generatedMemberIndex;
        c.number = p.number;
        c.label = p.label;
        c.sigKey = p.sigKey;
        c.alt = p.alt;
        c.spec = p.spec;
        c.solera = p.solera;
        c.shortPost = p.shortPost;
        c.anchorPost = p.anchorPost;
        c.fixedContour = p.fixedContour;
        c.noGap = p.noGap;
        c.doorLeaf = p.doorLeaf;
        if (p.contour2D != null) {
            c.contour2D = new double[p.contour2D.length][];
            for (int i = 0; i < p.contour2D.length; i++) {
                c.contour2D[i] = new double[]{p.contour2D[i][0] + dx, p.contour2D[i][1] + dy};
            }
        }
        return c;
    }

    /**
     * Postes de la plantilla borrados uno por uno: la clave se guardo con la posicion en el marco (donde se toco); se
     * pasa a la hoja y se quita solo ahi.
     */
    private static void removeDeleted(ProjectModel m, double[] r, boolean mir) {
        if (m.autoDeleted == null || m.autoDeleted.isEmpty()) return;
        StringBuilder loc = new StringBuilder();
        for (String t : m.autoDeleted.split(";")) {
            String[] v = t.trim().split(",");
            if (v.length != 3) continue;
            try {
                double x = Double.parseDouble(v[0]) - r[0];
                double y = Double.parseDouble(v[1]) - r[1];
                double a = Double.parseDouble(v[2]);
                if (mir) {
                    x = -x;
                    a = (180.0 - a) % 180.0;
                }
                if (loc.length() > 0) loc.append(';');
                loc.append(String.format(Locale.US, "%.2f,%.2f,%.1f", x, y, a));
            } catch (NumberFormatException ignored) {
                // dato viejo: se ignora
            }
        }
        String keep = m.autoDeleted;
        m.autoDeleted = loc.toString();
        try {
            GeometryEngine.removeAutoDeleted(m);
        } finally {
            m.autoDeleted = keep;
        }
    }
}
