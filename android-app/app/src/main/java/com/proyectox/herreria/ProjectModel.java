package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;

public class ProjectModel {
    public enum ShapeType {
        RECTANGLE("Cuadrado / Rectángulo", 4),
        HEXAGON("Hexágono Regular (6 lados)", 6),
        OCTAGON("Octágono Regular (8 lados)", 8);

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
        DIAGONAL("Barrotes Diagonales (45°/60°)"),
        PIZZA_RADIAL("Radial tipo 'Pizza' al centro");

        public final String label;
        InfillType(String label) {
            this.label = label;
        }
    }

    public static class CutPiece {
        public String group;
        public String profileName;
        public int quantity;
        public double lengthCm;
        public String cutAngles;
        public double x1, y1, x2, y2;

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

    public String projectName = "Protector Herrería";
    public String workshopName = "Taller de Herrería";
    public ShapeType shape = ShapeType.RECTANGLE;
    public boolean isOuterMeasure = true;
    public double widthCm = 100.0;
    public double heightCm = 100.0;

    public String frameProfileName = "Tubular 2\" x 1\"";
    public String frameGauge = "Cal. 16 (1.52 mm)";
    public double frameSideAIn = 2.0;
    public double frameSideBIn = 1.0;
    public boolean frameEdgeOn = true;
    public boolean frameMitreCut = true;
    public double frameStockLenM = 6.0;
    public double frameStockPrice = 380.0;

    public InfillType infillType = InfillType.VERTICAL;
    public int infillCount = 4;
    public double centerHubDiameterCm = 12.0;
    public String infillProfileName = "Tubular 1\" x 1\"";
    public String infillGauge = "Cal. 18 (1.21 mm)";
    public double infillSideAIn = 1.0;
    public double infillSideBIn = 1.0;
    public boolean infillEdgeOn = true;
    public double infillStockLenM = 6.0;
    public double infillStockPrice = 240.0;

    public double kerfMm = 2.5;
    public double minUsableScrapCm = 25.0;
    public double consumablesCost = 80.0;
    public double laborCost = 450.0;

    public double frameFaceCm;
    public double frameDepthCm;
    public double infillFaceCm;
    public double infillDepthCm;

    public double innerWidthCm;
    public double innerHeightCm;
    public double clearSpacingCm;
    public double centerToCenterSpacingCm;
    public String cornerAngleSummary;
    public String spacingAdvisory;

    public List<CutPiece> outerSegments = new ArrayList<>();
    public List<CutPiece> innerSegments = new ArrayList<>();
    public List<CutPiece> cutList = new ArrayList<>();
    public StockResult frameStockResult;
    public StockResult infillStockResult;
    public double totalPurchaseCost;
    public double totalProjectQuote;
}
