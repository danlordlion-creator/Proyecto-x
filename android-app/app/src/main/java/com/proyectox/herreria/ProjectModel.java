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

    public final List<CustomStroke> customStrokes = new ArrayList<>();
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
    public double totalPurchaseCost;
    public double totalExtrasCost;
    public double totalProjectQuote;

    /**
     * Cotas de luz editadas por el usuario para el PDF de taller.
     * null = el PDF usa las cotas automaticas (GapDimensions.compute).
     */
    public List<GapDimensions.Gap> pdfGaps = null;
}
