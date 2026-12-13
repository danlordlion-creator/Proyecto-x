package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;

public class ProjectModel {

    public enum ShapeType {
        RECTANGLE("Cuadrado / Rectángulo", 4),
        HEXAGON("Hexágono Regular (6 lados)", 6),
        OCTAGON("Octágono Regular (8 lados)", 8),
        /** Plantilla de puerta: 2 lados + parte superior (abierta abajo). */
        DOOR3("Plantilla 3 lados (puerta: 2 lados y parte superior)", 4),
        /** Marco circular (aro). Se calcula como un poligono de muchos lados para el relleno. */
        CIRCLE("Marco circular (aro)", 64);

        public final String label;
        public final int sides;

        ShapeType(String label, int sides) {
            this.label = label;
            this.sides = sides;
        }
    }

    public enum InfillType {
        NONE("Sin relleno (Solo marco)"),
        VERTICAL("Barrotes Verticales"),
        HORIZONTAL("Barrotes Horizontales"),
        DIAGONAL("Barrotes Diagonales"),
        CROSS_HV("Cruz (+ Horizontal y Vertical)"),
        CROSS_X("Equis (X Esquina a Esquina)"),
        PIZZA_RADIAL("Radial tipo 'Pizza' al centro"),
        CUSTOM_BRUSH("Dibujo libre con Pincel");

        public final String label;

        InfillType(String label) {
            this.label = label;
        }
    }

    public enum UnitSystem {
        METRIC("Métrico (cm / m)"),
        IMPERIAL("Imperial (in / ft)");

        public final String label;

        UnitSystem(String label) {
            this.label = label;
        }
    }

    public static class CustomStroke {
        public final List<double[]> pointsCm = new ArrayList<>();
        public int copies = 1;
        public double angleOffsetDeg = 0.0;
        public final List<Integer> skippedIndices = new ArrayList<>();
        /** 0 = poste largo (de siempre), 1 = poste corto, 2 = cortos intercalados con largos. */
        public int postMode = 0;
        /** Largo (cm) de los postes cortos de este grupo. 0 = todavia sin definir (se toma del trazo). */
        public double shortLenCm = 0.0;
        /** Pincel intercalado: el grupo alterna el material elegido con el material alterno. */
        public boolean altMaterial = false;
        /** Material "normal" y material alterno tal como estaban al dibujar este grupo (no cambian si luego se elige otro). */
        public MatSnap mainMat = null;
        public MatSnap altMat = null;
    }

    /** Foto de un material (perfil + calibre + medidas) para que lo ya dibujado no cambie al elegir otro material. */
    public static class MatSnap {
        public String profileName = "";
        public String gauge = "";
        public String desc = "";
        public double sideAIn = 1.0;
        public double sideBIn = 1.0;
        public boolean edgeOn = true;
        public boolean round = false;
        public double stockPrice = 0.0;
        public double faceCm = 2.54;
        public double depthCm = 2.54;

        public String key() {
            return profileName + "|" + gauge;
        }

        public boolean isSolera() {
            return profileName != null && profileName.startsWith("Solera");
        }
    }

    /**
     * Solera dibujada a mano: una sola pieza entera, detras de los postes cortos de un grupo.
     * Si existe un grupo identico y opuesto (arriba/abajo o izquierda/derecha), el motor agrega la solera en espejo.
     */
    public static class Solera {
        /** Punto exacto dibujado (centro del trazo) y direccion del eje de la solera (multiplo de 45 grados). */
        public double cx, cy;
        public double angleDeg;
        public MatSnap mat;
        /** Ajuste "Distancia al marco": positivo = la solera se aleja del marco, negativo = se acerca. */
        public double offsetCm = 0.0;
        public int groupIdx = -1;
        // Resultado del ultimo calculo
        public boolean valid = false;
        public boolean mirrored = false;
        public double distFrameCm = 0.0;
    }

    public static class EndCapGeometry {
        public double hitX;
        public double hitY;
        public double wallUx = 1.0;
        public double wallUy = 0.0;
        public double wallNx = 0.0;
        public double wallNy = 1.0;
        public double pipeAngleDeg = 90.0;
        public double sawAngleDeg = 0.0;
        public String limitingProfile = "Marco";
    }

    public static class CutPiece {
        public String group;
        public String profileName;
        public int quantity;
        public double lengthCm;
        public String cutAngles;
        /** Tramos que vienen de una misma barra partida comparten este numero (-1 = pieza entera). */
        public int lineId = -1;
        public double x1, y1, x2, y2;
        public double widthCm = 2.54;
        public double depthCm = 2.54;
        public double dirUx = 1.0;
        public double dirUy = 0.0;
        public int sourceStrokeIndex = -1;
        public int generatedMemberIndex = -1;
        public double cutAngleADeg = 90.0;
        public double cutAngleBDeg = 90.0;
        public EndCapGeometry endA = new EndCapGeometry();
        public EndCapGeometry endB = new EndCapGeometry();
        public double[][] contour2D;
        /** Numero de pieza (1,2,3...) asignado por PieceNumbering; 0 = sin numero. */
        public int number = 0;
        /** Texto que se dibuja: "3" para postes, "M1" para piezas de marco. */
        public String label = "";
        /** Firma geometrica (largo + tipo de corte en cada extremo) usada para agrupar. */
        public String sigKey = "";
        /** true = la pieza (grupo Interior) es del material alterno (intercalado redondo / cuadrado). */
        public boolean alt = false;
        /** Material propio de la pieza (null = el material de relleno / alterno actual). */
        public MatSnap mat = null;
        /** 0 = poste / barrote, 1 = solera (va detras de los postes, nunca en tramos). */
        public int kind = 0;

        /** Clave de material: dos piezas con la misma clave son del mismo material. */
        public String matKey() {
            if (mat != null) return mat.key();
            return alt ? "#ALT" : "#MAIN";
        }

        public CutPiece(String group, String profileName, int quantity, double lengthCm, String cutAngles,
                        double x1, double y1, double x2, double y2) {
            this.group = group;
            this.profileName = profileName;
            this.quantity = quantity;
            this.lengthCm = lengthCm;
            this.cutAngles = cutAngles;
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
        }
    }

    public static class StockResult {
        public String roleTitle;
        public String profileDesc;
        public int stockBarsNeeded;
        public double stockLengthCm;
        public double totalUsedNetCm;
        public double usableScrapCm;
        public double wasteScrapCm;
        public double purchaseCost;
        public double netMaterialCost;
        public List<String> barLayouts = new ArrayList<>();
    }

    public int languageIndex = 0;
    public UnitSystem unitSystem = UnitSystem.METRIC;
    public String currencyCode = "MXN";
    public String currencySymbol = "$";

    public String projectName = "Protector Herrería";
    public String workshopName = "Taller de Herrería";
    public ShapeType shape = ShapeType.RECTANGLE;
    public boolean isOuterMeasure = true;
    public double widthCm = 100.0;
    public double heightCm = 100.0;

    public String frameProfileName = "Tubular 2\" x 1\"";
    public String frameGauge = "Cal. 16 (1.52 mm)";
    /** Tipo de material completo (ej. "Perfil Rectangular (PTR) 2\" x 1\"") para el PDF de cliente. */
    public String frameMaterialDesc = "Perfil Rectangular (PTR) 2\" x 1\"";
    public double frameSideAIn = 2.0;
    public double frameSideBIn = 1.0;
    public boolean frameEdgeOn = true;
    public boolean frameMitreCut = true;
    /** true si el material elegido es tubo redondo (se dibuja como cilindro en 3D). */
    public boolean frameRound = false;
    public double frameStockLenM = 6.0;
    public double frameStockPrice = 380.0;

    public InfillType infillType = InfillType.VERTICAL;
    public int infillCount = 4;
    public boolean enableSecondDirection = false;
    public int secondCount = 3;
    public boolean showCenterHubCircle = false;
    public double centerHubDiameterCm = 0.0;
    public String infillProfileName = "Tubular 1\" x 1\"";
    public String infillGauge = "Cal. 18 (1.21 mm)";
    public String infillMaterialDesc = "PTR Cuadrado 1\" x 1\"";
    public double infillSideAIn = 1.0;
    public double infillSideBIn = 1.0;
    public boolean infillEdgeOn = true;
    public boolean infillRound = false;
    public double infillStockLenM = 6.0;
    public double infillStockPrice = 240.0;

    /** Intercalado de barrotes: 0 = no, 1 = Plantilla A (centro redondo), 2 = Plantilla B (centro cuadrado). */
    public int altTemplate = 0;
    /** Material alterno (segundo material del pincel intercalado y de las plantillas A / B). */
    public String altProfileName = "Tubo Red. Mec. 1\"";
    public String altGauge = "Cal. 18 (1.21 mm)";
    public String altMaterialDesc = "Tubo Redondo Mecánico 1\"";
    public double altSideAIn = 1.0;
    public double altSideBIn = 1.0;
    public boolean altEdgeOn = true;
    public boolean altRound = true;
    public double altStockPrice = 240.0;
    public double altFaceCm = 2.54;
    public double altDepthCm = 2.54;

    /** Modo de dibujo del pincel para los trazos NUEVOS: 0 = largo, 1 = corto, 2 = cortos intercalados con largos. */
    public int brushPostMode = 0;
    /** Pincel intercalado activo para los trazos NUEVOS. */
    public boolean brushAltOn = false;

    public final List<CustomStroke> customStrokes = new ArrayList<>();
    /** Soleras dibujadas (la ultima es la "en turno": la unica que ajusta la distancia al marco). */
    public final List<Solera> soleras = new ArrayList<>();
    public int activeStrokeIndex = -1;
    public double brushTiltAdjustDeg = 0.0;
    public int maxAllowedCopiesForActiveStroke = 40;

    public double kerfMm = 2.5;
    public double minUsableScrapCm = 25.0;
    public double consumablesCost = 0.0;
    public double laborCost = 0.0;
    public double paintCost = 0.0;

    public double frameFaceCm;
    public double frameDepthCm;
    public double infillFaceCm;
    public double infillDepthCm;

    public double innerWidthCm;
    public double innerHeightCm;
    public double clearSpacingCm;
    /** Luz libre del Sentido 2 cuando es una cuadricula (0 si no aplica). */
    public double clearSpacingSecondCm;
    /** El motor recorto Sentido 1 / Sentido 2 porque ya no cabian mas barrotes con la luz minima. */
    public boolean countsClamped = false;
    public double centerToCenterSpacingCm;
    public String cornerAngleSummary;
    public String spacingAdvisory;

    public List<CutPiece> outerSegments = new ArrayList<>();
    public List<CutPiece> innerSegments = new ArrayList<>();
    public List<CutPiece> cutList = new ArrayList<>();
    public StockResult frameStockResult;
    public StockResult infillStockResult;
    /** Tramos del material alterno (null si no hay piezas del material alterno). */
    public StockResult altStockResult;
    /** Tramos de otros materiales ya dibujados (los que ya no son el relleno ni el alterno actuales). */
    public List<StockResult> extraStockResults = new ArrayList<>();
    public double totalPurchaseCost;
    public double totalExtrasCost;
    public double totalProjectQuote;

    /** Ancho de cara (cm) de una pieza interior: del material normal o del alterno. */
    public double faceOf(CutPiece p) {
        if (p != null && p.mat != null) return p.mat.faceCm;
        return (p != null && p.alt) ? altFaceCm : infillFaceCm;
    }

    public double depthOf(CutPiece p) {
        if (p != null && p.mat != null) return p.mat.depthCm;
        return (p != null && p.alt) ? altDepthCm : infillDepthCm;
    }

    public boolean roundOf(CutPiece p) {
        if (p != null && p.mat != null) return p.mat.round;
        return (p != null && p.alt) ? altRound : infillRound;
    }

    private static MatSnap snapOf(String profile, String gauge, String desc, double a, double b,
                                  boolean edgeOn, boolean round, double price) {
        MatSnap k = new MatSnap();
        k.profileName = profile;
        k.gauge = gauge;
        k.desc = desc;
        k.sideAIn = a;
        k.sideBIn = b;
        k.edgeOn = edgeOn;
        k.round = round;
        k.stockPrice = price;
        k.faceCm = (edgeOn ? b : a) * 2.54;
        k.depthCm = (edgeOn ? a : b) * 2.54;
        return k;
    }

    /** Foto del material de relleno que esta elegido ahora. */
    public MatSnap snapMain() {
        return snapOf(infillProfileName, infillGauge, infillMaterialDesc, infillSideAIn, infillSideBIn,
                infillEdgeOn, infillRound, infillStockPrice);
    }

    /** Foto del material alterno que esta elegido ahora. */
    public MatSnap snapAlt() {
        return snapOf(altProfileName, altGauge, altMaterialDesc, altSideAIn, altSideBIn,
                altEdgeOn, altRound, altStockPrice);
    }

    /** Guarda los materiales vigentes en un grupo nuevo: si luego se cambia de material, este grupo no cambia. */
    public void captureMaterials(CustomStroke s) {
        s.mainMat = snapMain();
        s.altMat = snapAlt();
    }

    /**
     * Cotas de luz editadas por el usuario para el PDF de taller.
     * null = el PDF usa las cotas automaticas (GapDimensions.compute).
     */
    public List<GapDimensions.Gap> pdfGaps = null;
}


