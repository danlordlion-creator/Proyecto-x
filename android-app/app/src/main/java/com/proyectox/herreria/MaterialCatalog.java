package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Catalogo de materiales: categoria -> medida -> calibres disponibles.
 * Es Java puro (sin Android) para poder probarlo en cualquier PC.
 *
 * El orden de las categorias y de las medidas es el mismo en que se capturaron.
 * Para tubo redondo mecanico el diametro es el nominal (se vende por diametro exterior).
 * Para tubo redondo cedula 30/40 la medida es nominal de tuberia (NPS); el diametro exterior
 * real es mayor y es el que se usa para dibujar (ver CEDULA_OD_IN).
 */
public final class MaterialCatalog {

    private MaterialCatalog() {
    }

    public static final class Gauge {
        public final String label;
        public final double mm;

        Gauge(String label, double mm) {
            this.label = label;
            this.mm = mm;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public static final class Size {
        /** Texto que se ve en la lista de medidas. */
        public final String label;
        /** Nombre corto del perfil (sale en la lista de cortes y resumen de materiales). */
        public final String profileName;
        public final double sideAIn;
        public final double sideBIn;
        /** Descripcion completa del material para el PDF de cliente (tipo + medida). */
        public String pdfDesc;
        /** true = tubo redondo (se dibuja como cilindro en la vista 3D). */
        public boolean round = false;
        /** true = solera (sideAIn = grosor, sideBIn = ancho). */
        public boolean solera = false;
        /** true = angulo (sideAIn y sideBIn = los dos lados; el lado mas ancho es el que va hacia arriba al pisar). */
        public boolean angle = false;
        /** true = canal en C (sideAIn = peralte, sideBIn = ancho de ala). */
        public boolean channel = false;
        public final List<Gauge> gauges = new ArrayList<>();

        Size(String label, String profileName, double a, double b) {
            this.label = label;
            this.profileName = profileName;
            this.sideAIn = a;
            this.sideBIn = b;
            this.pdfDesc = profileName;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public static final class Category {
        public final String title;
        public final boolean legacy;
        public final List<Size> sizes = new ArrayList<>();

        Category(String title, boolean legacy) {
            this.title = title;
            this.legacy = legacy;
        }

        @Override
        public String toString() {
            return title;
        }
    }

    public static final List<Category> CATEGORIES = new ArrayList<>();

    // ------------------------------------------------------------------
    // Datos. Formato de calibre: "numero:espesor_mm"  (1/4:6.35 = solera de 1/4")
    // ------------------------------------------------------------------

    /** Angulo de acero lados iguales A-36: "lado|calibres/espesores". */
    private static final String[] ANGULO_IGUAL = {
            "3/4|12:2.67,1/8:3.18",
            "1|12:2.67,1/8:3.18,3/16:4.76,1/4:6.35",
            "1 1/4|12:2.67,1/8:3.18,3/16:4.76,1/4:6.35",
            "1 1/2|12:2.67,1/8:3.18,5/32:3.97,3/16:4.76,1/4:6.35",
            "2|1/8:3.18,5/32:3.97,3/16:4.76,1/4:6.35,5/16:7.94,3/8:9.53",
            "2 1/2|3/16:4.76,1/4:6.35,5/16:7.94,3/8:9.53",
            "3|3/16:4.76,1/4:6.35,5/16:7.94,3/8:9.53,1/2:12.70",
            "3 1/2|1/4:6.35,5/16:7.94,3/8:9.53,1/2:12.70",
            "4|1/4:6.35,5/16:7.94,3/8:9.53,1/2:12.70,5/8:15.88,3/4:19.05"
    };

    /** Angulo de acero lados desiguales A-36: "ladoA|ladoB|espesores". */
    private static final String[] ANGULO_DESIGUAL = {
            "3|2|3/16:4.76,1/4:6.35",
            "4|3|1/4:6.35,3/8:9.53",
            "6|4|5/16:7.94,3/8:9.53,1/2:12.70"
    };

    /** Angulo de lamina ligera (doblado en frio): "lado|calibres". */
    private static final String[] ANGULO_LAMINA = {
            "3/4|14:1.90,16:1.50,18:1.21,20:0.91",
            "1|14:1.90,16:1.50,18:1.21,20:0.91",
            "1 1/4|14:1.90,16:1.50,18:1.21,20:0.91",
            "1 1/2|14:1.90,16:1.50,18:1.21,20:0.91"
    };

    private static final String[] PTR_CUADRADO = {
            "1/2|20:0.91",
            "5/8|20:0.91",
            "3/4|20:0.91,18:1.21,16:1.50,14:1.90",
            "1|20:0.91,18:1.21,16:1.50,14:1.90,12:2.67,11:3.05",
            "1 1/4|20:0.91,18:1.21,16:1.50,14:1.90,12:2.67,11:3.05",
            "1 1/2|20:0.91,16:1.50,14:1.90,12:2.67,11:3.05,9:3.80",
            "1 3/4|14:1.90,11:3.05",
            "2|20:0.91,16:1.50,14:1.90,12:2.67,11:3.05,9:3.80,7:4.76,1/4:6.35",
            "2 1/2|14:1.90,12:2.67,11:3.05,9:3.80,7:4.76,1/4:6.35",
            "3|14:1.90,11:3.05,9:3.80,7:4.76,1/4:6.35",
            "3 1/2|11:3.05,9:3.80,7:4.76,1/4:6.35",
            "4|14:1.90,11:3.05,9:3.80,7:4.76,1/4:6.35",
            "5|11:3.05,9:3.80,7:4.76,1/4:6.35",
            "6|11:3.05,9:3.80,7:4.76,1/4:6.35"
    };

    private static final String[] PTR_RECTANGULAR = {
            "1 x 1/2|20:0.91",
            "1 1/2 x 3/4|20:0.91,18:1.21,16:1.50,14:1.90",
            "2 x 1|20:0.91,16:1.50,14:1.90,12:2.67,11:3.05",
            "2 1/2 x 1 1/2|20:0.91,14:1.90,12:2.67,11:3.05",
            "3 x 1|20:0.91,16:1.50,14:1.90,11:3.05",
            "3 x 1 1/2|20:0.91,14:1.90,12:2.67,11:3.05,9:3.80",
            "3 x 2|14:1.90,12:2.67,11:3.05,9:3.80,7:4.76",
            "4 x 1 1/2|20:0.91,14:1.90,11:3.05",
            "4 x 2|14:1.90,12:2.67,11:3.05,9:3.80,7:4.76,1/4:6.35",
            "4 x 3|14:1.90,11:3.05,9:3.80,7:4.76,1/4:6.35",
            "5 x 3|11:3.05,9:3.80,7:4.76",
            "6 x 2|14:1.90,11:3.05,9:3.80,7:4.76,1/4:6.35",
            "6 x 3|11:3.05,9:3.80,7:4.76,1/4:6.35",
            "6 x 4|11:3.05,9:3.80,7:4.76,1/4:6.35",
            "8 x 4|11:3.05,9:3.80,7:4.76,1/4:6.35"
    };

    private static final String[] TUBO_MECANICO = {
            "3/8|20:0.91",
            "1/2|20:0.91,18:1.21,16:1.50,14:1.90",
            "5/8|20:0.91,18:1.21,16:1.50,14:1.90",
            "3/4|20:0.91,18:1.21,16:1.50,14:1.90",
            "7/8|20:0.91,18:1.21,16:1.50,14:1.90",
            "1|20:0.91,18:1.21,16:1.50,14:1.90,12:2.67,11:3.05",
            "1 1/4|20:0.91,18:1.21,16:1.50,14:1.90,12:2.67,11:3.05",
            "1 3/8|20:0.91,18:1.21,16:1.50,14:1.90,12:2.67",
            "1 1/2|20:0.91,18:1.21,16:1.50,14:1.90,12:2.67,11:3.05",
            "1 3/4|16:1.50,14:1.90,12:2.67,11:3.05",
            "2|20:0.91,16:1.50,14:1.90,12:2.67,11:3.05",
            "2 1/2|14:1.90,12:2.67,11:3.05",
            "3|14:1.90,12:2.67,11:3.05",
            "4|14:1.90,11:3.05"
    };

    /** Tubo cedula: "medida nominal|cedula:calibre:mm/cedula:calibre:mm" (calibre vacio = solo espesor). */
    private static final String[] TUBO_CEDULA = {
            "1/2|30:14:1.90/40:12:2.77",
            "3/4|30:14:1.90/40:12:2.87",
            "1|30:13:2.20/40:10:3.38",
            "1 1/4|30:13:2.20/40:10:3.56",
            "1 1/2|30:13:2.26/40:10:3.68",
            "2|30:12:2.67/40:9:3.91",
            "2 1/2|30:11:3.05/40::5.16",
            "3|30:11:3.05/40::5.49",
            "4|30:11:3.05/40::6.02"
    };

    /**
     * Diametro exterior real (pulgadas) del tubo cedula segun su medida nominal.
     * Si tu proveedor maneja otro diametro, se cambia aqui.
     */
    private static final String[] CEDULA_OD_IN = {
            "1/2=0.840", "3/4=1.050", "1=1.315", "1 1/4=1.660", "1 1/2=1.900",
            "2=2.375", "2 1/2=2.875", "3=3.500", "4=4.500"
    };

    /** Perfiles que ya existian en la app (se conservan al final, con calibres genericos). */
    private static final String[][] LEGACY = {
            {"Tubular 2\" x 1\"", "2.0", "1.0"},
            {"Tubular 2\" x 2\"", "2.0", "2.0"},
            {"Tubular 1 1/2\" x 1 1/2\"", "1.5", "1.5"},
            {"Tubular 1 1/2\" x 3/4\"", "1.5", "0.75"},
            {"Tubular 1\" x 1\"", "1.0", "1.0"},
            {"Tubular 3/4\" x 3/4\"", "0.75", "0.75"},
            {"Tubular 1/2\" x 1/2\"", "0.5", "0.5"},
            {"PTR 2\" x 2\"", "2.0", "2.0"},
            {"PTR 3\" x 1 1/2\"", "3.0", "1.5"},
            {"Solera 1\" x 1/4\"", "1.0", "0.25"}
    };

    /** Soleras: "grosor|mm|anchos disponibles". Ancho en pulgadas -> mm segun la lista del catalogo. */
    private static final String[] SOLERA = {
            "1/8|3.2|1/2,5/8,3/4,1,1 1/4,1 1/2,2,2 1/2,3,4",
            "3/16|4.8|1/2,3/4,1,1 1/4,1 1/2,2,2 1/2,3,4",
            "1/4|6.3|1/2,3/4,1,1 1/4,1 1/2,2,2 1/2,3,4,5,6",
            "5/16|7.9|1 1/2,2,2 1/2,3,4,5,6",
            "3/8|9.5|1,1 1/4,1 1/2,2,2 1/2,3,4,5,6,8,10,12",
            "1/2|12.7|1,1 1/4,1 1/2,2,2 1/2,3,4,5,6,8,10,12",
            "5/8|15.9|1 1/2,2,2 1/2,3,4,5,6,8,10,12",
            "3/4|19.0|1 1/2,2,2 1/2,3,4,5,6,8,10,12",
            "1|25.4|2,2 1/2,3,4,5,6,8,10,12"
    };

    private static final String[] SOLERA_ANCHO_MM = {
            "1/2=12.7", "5/8=15.9", "3/4=19.0", "1=25.4", "1 1/4=31.7", "1 1/2=38.1", "2=50.8", "2 1/2=63.5",
            "3=76.2", "4=101.6", "5=127.0", "6=152.4", "8=203.2", "10=254.0", "12=304.8"
    };

    private static String soleraAnchoMm(String w) {
        for (String e : SOLERA_ANCHO_MM) {
            String[] p = e.split("=");
            if (p[0].equals(w)) return p[1];
        }
        return String.format(Locale.US, "%.1f", parseInches(w) * 25.4);
    }

    private static final String LEGACY_GAUGES = "20:0.91,18:1.21,16:1.50,14:1.90,12:2.67,11:3.05";

    /** Canal en C (polin / canal monten rolado en frio): "peralte|ala|calibres". */
    private static final String[] CANAL_C = {
            "3|1 1/2|14:1.90,12:2.66,10:3.42",
            "3|2|14:1.90,12:2.66,10:3.42",
            "4|1 1/2|14:1.90,12:2.66,10:3.42",
            "4|2|14:1.90,12:2.66,10:3.42",
            "5|2|14:1.90,12:2.66,10:3.42",
            "6|2|14:1.90,12:2.66,10:3.42",
            "6|2 1/2|14:1.90,12:2.66,10:3.42",
            "8|2|14:1.90,12:2.66,10:3.42",
            "8|2 1/2|14:1.90,12:2.66,10:3.42",
            "8|3|14:1.90,12:2.66,10:3.42",
            "10|2 1/2|14:1.90,12:2.66,10:3.42",
            "10|3|14:1.90,12:2.66,10:3.42",
            "12|2 1/2|14:1.90,12:2.66,10:3.42",
            "12|3|14:1.90,12:2.66,10:3.42",
            "14|3|12:2.66,10:3.42"
    };

    /**
     * Materiales exclusivos de las zancas (y triangulos) de las escaleras rectas: canal en C y PTR de 6" o mas
     * (cuadrado y rectangular). No aparecen en las demas listas.
     */
    public static final List<Category> STRINGER_CATEGORIES = new ArrayList<>();

    static {
        Category c1 = new Category("PTR Cuadrado", false);
        for (String row : PTR_CUADRADO) {
            String[] p = row.split("\\|");
            double s = parseInches(p[0]);
            Size sz = new Size(inchLabel(p[0]) + " x " + inchLabel(p[0]),
                    "PTR Cuad. " + inchLabel(p[0]) + " x " + inchLabel(p[0]), s, s);
            addGauges(sz, p[1]);
            sz.pdfDesc = c1.title + " " + sz.label;
            c1.sizes.add(sz);
        }
        CATEGORIES.add(c1);

        Category c2 = new Category("Perfil Rectangular (PTR)", false);
        for (String row : PTR_RECTANGULAR) {
            String[] p = row.split("\\|");
            String[] ab = p[0].split(" x ");
            Size sz = new Size(inchLabel(ab[0]) + " x " + inchLabel(ab[1]),
                    "PTR Rect. " + inchLabel(ab[0]) + " x " + inchLabel(ab[1]),
                    parseInches(ab[0]), parseInches(ab[1]));
            addGauges(sz, p[1]);
            sz.pdfDesc = c2.title + " " + sz.label;
            c2.sizes.add(sz);
        }
        CATEGORIES.add(c2);

        Category c3 = new Category("Tubo Redondo Mecánico", false);
        for (String row : TUBO_MECANICO) {
            String[] p = row.split("\\|");
            double d = parseInches(p[0]);
            Size sz = new Size(inchLabel(p[0]), "Tubo Red. Mec. " + inchLabel(p[0]), d, d);
            addGauges(sz, p[1]);
            sz.pdfDesc = c3.title + " " + sz.label;
            sz.round = true;
            c3.sizes.add(sz);
        }
        CATEGORIES.add(c3);

        Category c4 = new Category("Tubo Redondo Cédula 30 / Cédula 40", false);
        for (String row : TUBO_CEDULA) {
            String[] p = row.split("\\|");
            double od = cedulaOd(p[0]);
            Size sz = new Size(inchLabel(p[0]) + String.format(Locale.US, " (Ø ext. %.3f\")", od),
                    "Tubo Red. Ced. " + inchLabel(p[0]), od, od);
            for (String g : p[1].split("/")) {
                String[] f = g.split(":", -1);
                double mm = Double.parseDouble(f[2]);
                String label = f[1].isEmpty()
                        ? String.format(Locale.US, "Cédula %s · %.2f mm", f[0], mm)
                        : String.format(Locale.US, "Cédula %s · Cal. %s (%.2f mm)", f[0], f[1], mm);
                sz.gauges.add(new Gauge(label, mm));
            }
            sz.pdfDesc = String.format(Locale.US, "Tubo Redondo Cédula %s (Ø ext. %.3f\")", inchLabel(p[0]), od);
            sz.round = true;
            c4.sizes.add(sz);
        }
        CATEGORIES.add(c4);

        Category cSol = new Category("Solera", false);
        for (String row : SOLERA) {
            String[] p = row.split("\\|");
            double gIn = parseInches(p[0]);
            double gMm = Double.parseDouble(p[1]);
            for (String w : p[2].split(",")) {
                double wIn = parseInches(w);
                String lbl = "Solera " + inchLabel(p[0]) + " \u00d7 " + inchLabel(w)
                        + " (grosor " + p[1] + " mm \u00d7 ancho " + soleraAnchoMm(w) + " mm)";
                Size sz = new Size(lbl, "Solera " + inchLabel(p[0]) + " x " + inchLabel(w), gIn, wIn);
                sz.solera = true;
                sz.gauges.add(new Gauge(String.format(Locale.US, "Grosor %s\" (%.1f mm)", p[0], gMm), gMm));
                sz.pdfDesc = "Solera " + inchLabel(p[0]) + " \u00d7 " + inchLabel(w);
                cSol.sizes.add(sz);
            }
        }
        CATEGORIES.add(cSol);

        Category cAngI = new Category("Ángulo de Acero Lados Iguales (A-36)", false);
        for (String row : ANGULO_IGUAL) {
            String[] p = row.split("\\|");
            Size sz = new Size(inchLabel(p[0]) + " x " + inchLabel(p[0]),
                    "Áng. A-36 " + inchLabel(p[0]) + " x " + inchLabel(p[0]),
                    parseInches(p[0]), parseInches(p[0]));
            sz.angle = true;
            sz.pdfDesc = "Ángulo de acero lados iguales A-36 " + inchLabel(p[0]) + " x " + inchLabel(p[0]);
            addGauges(sz, p[1]);
            cAngI.sizes.add(sz);
        }
        CATEGORIES.add(cAngI);

        Category cAngD = new Category("Ángulo de Acero Lados Desiguales (A-36)", false);
        for (String row : ANGULO_DESIGUAL) {
            String[] p = row.split("\\|");
            Size sz = new Size(inchLabel(p[0]) + " x " + inchLabel(p[1]),
                    "Áng. A-36 " + inchLabel(p[0]) + " x " + inchLabel(p[1]),
                    parseInches(p[0]), parseInches(p[1]));
            sz.angle = true;
            sz.pdfDesc = "Ángulo de acero lados desiguales A-36 " + inchLabel(p[0]) + " x " + inchLabel(p[1]);
            addGauges(sz, p[2]);
            cAngD.sizes.add(sz);
        }
        CATEGORIES.add(cAngD);

        Category cAngL = new Category("Ángulo de Lámina Ligera (doblado en frío)", false);
        for (String row : ANGULO_LAMINA) {
            String[] p = row.split("\\|");
            Size sz = new Size(inchLabel(p[0]) + " x " + inchLabel(p[0]),
                    "Áng. Lám. " + inchLabel(p[0]) + " x " + inchLabel(p[0]),
                    parseInches(p[0]), parseInches(p[0]));
            sz.angle = true;
            sz.pdfDesc = "Ángulo de lámina ligera (doblado en frío) " + inchLabel(p[0]) + " x " + inchLabel(p[0]);
            addGauges(sz, p[1]);
            cAngL.sizes.add(sz);
        }
        CATEGORIES.add(cAngL);

        Category c5 = new Category("Otros perfiles (anteriores)", true);
        for (String[] l : LEGACY) {
            Size sz = new Size(l[0], l[0], Double.parseDouble(l[1]), Double.parseDouble(l[2]));
            addGauges(sz, LEGACY_GAUGES);
            c5.sizes.add(sz);
        }
        CATEGORIES.add(c5);

        Category cc = new Category("Canal en C (polín / canal montén)", false);
        for (String row : CANAL_C) {
            String[] p = row.split("\\|");
            Size sz = new Size(inchLabel(p[0]) + " x " + inchLabel(p[1]) + " (peralte x ala)",
                    "Canal C " + inchLabel(p[0]) + " x " + inchLabel(p[1]),
                    parseInches(p[0]), parseInches(p[1]));
            sz.channel = true;
            sz.pdfDesc = "Canal en C (polín / canal montén) " + inchLabel(p[0]) + " x " + inchLabel(p[1]);
            addGauges(sz, p[2]);
            cc.sizes.add(sz);
        }
        STRINGER_CATEGORIES.add(cc);
        Category sq = new Category("PTR Cuadrado (6\" o más)", false);
        for (Size z : c1.sizes) {
            if (Math.max(z.sideAIn, z.sideBIn) >= 6.0 - 1e-9) sq.sizes.add(z);
        }
        if (!sq.sizes.isEmpty()) STRINGER_CATEGORIES.add(sq);
        Category rc = new Category("Perfil Rectangular PTR (6\" o más)", false);
        for (Size z : c2.sizes) {
            if (Math.max(z.sideAIn, z.sideBIn) >= 6.0 - 1e-9) rc.sizes.add(z);
        }
        if (!rc.sizes.isEmpty()) STRINGER_CATEGORIES.add(rc);
    }

    private static void addGauges(Size sz, String spec) {
        for (String g : spec.split(",")) {
            String[] f = g.split(":");
            double mm = Double.parseDouble(f[1]);
            String label = f[0].contains("/")
                    ? String.format(Locale.US, "%s\" (%.2f mm)", f[0], mm)
                    : String.format(Locale.US, "Cal. %s (%.2f mm)", f[0], mm);
            sz.gauges.add(new Gauge(label, mm));
        }
    }

    private static double cedulaOd(String nominal) {
        for (String e : CEDULA_OD_IN) {
            String[] p = e.split("=");
            if (p[0].equals(nominal)) return Double.parseDouble(p[1]);
        }
        return parseInches(nominal);
    }

    /** "1 1/2" -> 1.5 ; "3/4" -> 0.75 ; "2" -> 2.0 */
    static double parseInches(String s) {
        double total = 0.0;
        for (String tok : s.trim().split("\\s+")) {
            if (tok.contains("/")) {
                String[] f = tok.split("/");
                total += Double.parseDouble(f[0]) / Double.parseDouble(f[1]);
            } else {
                total += Double.parseDouble(tok);
            }
        }
        return total;
    }

    private static String inchLabel(String s) {
        return s.trim() + "\"";
    }

    // ------------------------------------------------------------------
    // Utilidades de busqueda
    // ------------------------------------------------------------------

    public static int categoryIndex(String title) {
        for (int i = 0; i < CATEGORIES.size(); i++) {
            if (CATEGORIES.get(i).title.equals(title)) return i;
        }
        return 0;
    }

    public static int sizeIndex(Category c, String label) {
        for (int i = 0; i < c.sizes.size(); i++) {
            if (c.sizes.get(i).label.equals(label)) return i;
        }
        return 0;
    }

    public static int gaugeIndexStartingWith(Size s, String prefix) {
        for (int i = 0; i < s.gauges.size(); i++) {
            if (s.gauges.get(i).label.startsWith(prefix)) return i;
        }
        return 0;
    }

    /**
     * Material "contrario" para el intercalado: a un perfil cuadrado / rectangular le corresponde un tubo
     * redondo mecanico de diametro parecido al ancho de su cara, y a un tubo redondo un PTR cuadrado de
     * lado parecido. Devuelve {indice de categoria, indice de medida}.
     */
    public static int[] complementOf(Size s) {
        int cat = s.round ? categoryIndex("PTR Cuadrado") : categoryIndex("Tubo Redondo Mecánico");
        double face = s.round ? s.sideAIn : s.sideBIn;
        Category c = CATEGORIES.get(cat);
        int best = 0;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < c.sizes.size(); i++) {
            double d = Math.abs(c.sizes.get(i).sideAIn - face);
            if (d < bestD - 1e-9) {
                bestD = d;
                best = i;
            }
        }
        return new int[]{cat, best};
    }

    /** Busca en la nueva lista el mismo calibre que estaba elegido (ej. "Cal. 16"); si no existe, el primero. */
    public static int matchGauge(Size s, String previousLabel) {
        if (previousLabel == null) return 0;
        int cut = previousLabel.indexOf(" (");
        String prefix = cut > 0 ? previousLabel.substring(0, cut) : previousLabel;
        for (int i = 0; i < s.gauges.size(); i++) {
            String l = s.gauges.get(i).label;
            if (l.equals(prefix) || l.startsWith(prefix + " (")) return i;
        }
        return 0;
    }
}
