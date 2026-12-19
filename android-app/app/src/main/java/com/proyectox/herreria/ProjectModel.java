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
        CIRCLE("Marco circular (aro)", 64),
        /** Marco con arco de medio punto (rectangulo con medio circulo arriba). */
        ARCH("Marco con arco de medio punto", 4),
        /** Marco rectangular con esquinas redondeadas (radio editable). */
        ROUNDED("Marco con esquinas redondeadas (radio editable)", 4),
        /** Marco para barandal de escalera: barandal de proteccion (recto, sin inclinacion). */
        STAIR_GUARD("Marco para barandal de escalera: Barandal de protección (recto)", 4),
        /** Marco para barandal de escalera: pasamanos con inclinacion de 25 a 45 grados. */
        STAIR_RAIL("Marco para barandal de escalera: Pasamanos (inclinado 25° a 45°)", 4),
        /** Escalera helicoidal: poste central, peldaños de ángulo con interior y placa de anclaje. */
        STAIR_HELICAL("Escalera helicoidal", 4),
        /** Escalera recta: dos zancas (canal en C o PTR) a los lados y los peldaños de angulo por dentro. */
        STAIR_STRAIGHT("Escalera recta con zancas laterales", 4),
        /** Escalera recta: una zanca al centro por debajo de los peldaños y un triangulo bajo cada peldaño. */
        STAIR_CENTRAL_TRI("Escalera recta con zanca central y triángulos", 4),
        /** Escalera recta: los peldaños encima de las dos zancas, con un triangulo bajo cada peldaño. */
        STAIR_TOP_TRI("Escalera recta con escalones encima de las zancas (triángulos)", 4),
        /** Escalera recta: zanca central quebrada (vertical desde el piso, inclinada y horizontal arriba). */
        STAIR_BENT("Escalera recta con zanca central quebrada", 4),
        /** Cubo / cajon (asadores, gabinetes): 4 postes, marcos de arriba y abajo, y puerta al frente con bisagras. */
        CUBE("Cubo / cajón con puerta (asador, gabinete)", 4);

        public final String label;
        public final int sides;

        ShapeType(String label, int sides) {
            this.label = label;
            this.sides = sides;
        }

        /** Figuras de esquinas a 90 grados cuyo hueco es una caja (rectangulo, puerta, barandal recto). */
        public boolean isBoxShape() {
            return this == RECTANGLE || this == DOOR3 || this == STAIR_GUARD;
        }

        /** Figuras con contorno propio (arco, esquinas redondeadas, pasamanos inclinado). */
        public boolean isCustomPoly() {
            return this == ARCH || this == ROUNDED || this == STAIR_RAIL || this == STAIR_HELICAL
                    || isStraightStair();
        }

        /** Cubo / cajon con puerta. */
        public boolean isCube() {
            return this == CUBE;
        }

        /** Plantillas de barandal de escalera (las unicas que permiten postes de anclaje con placa). */
        public boolean isStair() {
            return this == STAIR_GUARD || this == STAIR_RAIL;
        }

        /** Escalera helicoidal (se dibuja un peldaño y se repite alrededor del poste central). */
        public boolean isHelical() {
            return this == STAIR_HELICAL;
        }

        /** Escalera recta de zancas laterales (peldaños de angulo entre dos zancas). */
        public boolean isStraightStair() {
            return this == STAIR_STRAIGHT || this == STAIR_CENTRAL_TRI || this == STAIR_TOP_TRI || this == STAIR_BENT;
        }

        /**
         * Acomodo de la escalera recta: 0 = zancas laterales, 1 = zanca central con triangulos, 2 = escalones encima
         * de las zancas con triangulos, 3 = zanca central quebrada.
         */
        public int straightLayout() {
            if (this == STAIR_CENTRAL_TRI) return 1;
            if (this == STAIR_TOP_TRI) return 2;
            if (this == STAIR_BENT) return 3;
            return 0;
        }

        /**
         * Escaleras de peldaños de angulo (helicoidal y recta): se dibuja y edita UN peldaño (su marco de angulo y su
         * interior) y se repite en toda la escalera.
         */
        public boolean isStepStair() {
            return this == STAIR_HELICAL || isStraightStair();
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

    /** Material "congelado" de un grupo de pincel: lo ya dibujado no cambia si luego se elige otro material. */
    public static class MatSpec {
        public String profileName = "";
        public String gauge = "";
        public String desc = "";
        public double sideAIn = 1.0;
        public double sideBIn = 1.0;
        public boolean edgeOn = true;
        public boolean round = false;
        /** true = solera (se dibuja plana: cara = ancho, fondo = grosor). */
        public boolean solera = false;
        public double stockPrice = 0.0;
        public double stockLenM = 6.0;
        public double faceCm = 2.54;
        public double depthCm = 2.54;

        public String key() {
            return profileName + "|" + gauge;
        }

        public static MatSpec make(String profileName, String gauge, String desc, double sideAIn, double sideBIn,
                                   boolean edgeOn, boolean round, boolean solera, double stockPrice, double stockLenM) {
            MatSpec s = new MatSpec();
            s.profileName = profileName;
            s.gauge = gauge;
            s.desc = desc;
            s.sideAIn = sideAIn;
            s.sideBIn = sideBIn;
            s.edgeOn = edgeOn;
            s.round = round;
            s.solera = solera;
            s.stockPrice = stockPrice;
            s.stockLenM = stockLenM;
            if (solera) {
                // Solera: sideA = grosor, sideB = ancho. Plana detras de los postes: cara = ancho, fondo = grosor.
                s.faceCm = sideBIn * 2.54;
                s.depthCm = sideAIn * 2.54;
            } else {
                s.faceCm = (edgeOn ? sideBIn : sideAIn) * 2.54;
                s.depthCm = (edgeOn ? sideAIn : sideBIn) * 2.54;
            }
            return s;
        }
    }

    public static class CustomStroke {
        /** Material de este grupo (se fija al dibujarlo). null = el material de relleno vigente. */
        public MatSpec spec = null;
        /** Material alterno de este grupo (solo pincel intercalado). */
        public MatSpec altSpec = null;
        /** true = solera: una sola pieza entera, detras de los postes, en el punto exacto dibujado. */
        public boolean solera = false;
        /** Solera: cm que se aleja del marco (positivo) o se acerca (negativo) respecto al punto dibujado. */
        public double distAdjCm = 0.0;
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
        /**
         * Cubo / cajon: -1 = no es del cubo; 0 = dibujado en la puerta; 1 = dibujado en las paredes (lados, atras y
         * abajo: el mismo diseño en las 4). En el cubo los puntos van en fraccion del hueco de la cara (-0.5 a 0.5).
         */
        public int cubeFace = -1;
        /**
         * Cubo: postes borrados en UNA sola pared (lados, atras o abajo), sin quitarlos de las demas.
         * Texto "cara:poste;cara:poste" (cara 1 a 4 como en CubeBox.PANEL_NAMES).
         */
        public String skippedPanels = "";
        /** Cubo, grupo dibujado en las patas (soleras): alto de la orilla de abajo de la primera solera al piso (cm). */
        public double floorCm = 0.0;
        /** Escalera recta, postes verticales dibujados con el pincel: lado de la escalera (-1 izquierdo, 1 derecho). */
        public int stairSide = 0;

        /** true si el poste 'member' de este grupo se borro solo en la cara 'panel' del cubo. */
        public boolean panelSkipped(int panel, int member) {
            if (skippedPanels == null || skippedPanels.isEmpty()) return false;
            String key = panel + ":" + member;
            for (String t : skippedPanels.split(";")) {
                if (t.trim().equals(key)) return true;
            }
            return false;
        }

        /** Borra el poste 'member' solo en la cara 'panel' del cubo. */
        public void addPanelSkip(int panel, int member) {
            if (panelSkipped(panel, member)) return;
            String key = panel + ":" + member;
            skippedPanels = (skippedPanels == null || skippedPanels.isEmpty()) ? key : skippedPanels + ";" + key;
        }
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
        /** Material propio de la pieza (grupos de pincel). null = el material de relleno / alterno vigente. */
        public MatSpec spec = null;
        /** true = solera (pieza entera detras de los postes). */
        public boolean solera = false;
        /** true = poste corto de un grupo de pincel. */
        public boolean shortPost = false;
        /** true = poste de anclaje (barandal de escalera): baja hasta el borde exterior del marco y lleva placa. */
        public boolean anchorPost = false;
        /** true = el contorno ya viene calculado (poste de anclaje de en medio): no se vuelve a recortar. */
        public boolean fixedContour = false;
        /** Pieza curva rolada (arco): radio del eje (cm) y barrido (grados). 0 = pieza recta. */
        public double arcRadiusCm = 0.0;
        public double arcSweepDeg = 0.0;
        /** Pieza curva: {x, y, dirX, dirY} donde se dibuja su numero; null = punto medio de la pieza. */
        public double[] labelPt = null;
        /** Pieza curva: tramos {ext_i, ext_i+1, int_i+1, int_i} para dibujarla en 3D sin lineas intermedias. */
        public java.util.List<double[][]> slices = null;
        /** Pieza curva: eje (polilinea) para dibujar el tubo redondo en 3D. */
        public double[][] centerline = null;
        /** true = pieza que se dibuja pero no cuenta para las cotas de luz (puerta del cubo, parrilla...). */
        public boolean noGap = false;
        /** Color de relleno propio en el PDF (0 = el de siempre). */
        public int drawColor = 0;
        /** Marco cuadrado / rectangular con puertas: 1 o 2 = pieza de la hoja (su marco o su relleno); 0 = no. */
        public int doorLeaf = 0;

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

    /** Espesor (1/4") y sobresalido (1") de la placa de anclaje, en cm. */
    public static final double PLATE_THICK_CM = 0.635;
    public static final double PLATE_OVERHANG_CM = 2.54;

    /** Placa de anclaje bajo un poste de anclaje: (cx, cy) = centro de su cara de arriba (pie del poste), en cm. */
    /** Pieza del centro del modo radial: anillo de radio exterior / interior (cm) y fondo (cm). */
    public static class HubPiece {
        /** 1 = tubo redondo, 2 = aro de PTR rolado. */
        public int type;
        public double rOut;
        public double rIn;
        public double depth;
        public String label = "";
    }

    public static class Plate {
        public double cx;
        public double cy;
        public double widthCm;
        public double depthCm;
        public double thickCm;
        public String label = "";
        /** true = tapa que cubre el hueco de arriba de un poste de anclaje (cy = parte de arriba de la tapa). */
        public boolean cap = false;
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
        /** Suma de los sobrantes de cada tramo que miden 1 m o mas (los menores no se cuentan). */
        public double leftoverCm;
        /** Cuantos tramos dejan un sobrante de 1 m o mas. */
        public int leftoverPieces;
        /** Texto del sobrante agrupado por largo, ej. "Sobrante en total: 6 tramos de 1.00 m". */
        public String leftoverText = "";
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
    /**
     * Pieza del centro del modo radial: 0 = ninguna, 1 = tubo redondo del catalogo (un tramo corto, del fondo del
     * marco), 2 = aro de PTR rolado del catalogo (con su diametro exterior). Si la pieza es mas grande que el nucleo,
     * los postes se acortan para que entre justo.
     */
    public int hubPieceType = 0;
    /**
     * Marco cuadrado / rectangular con puertas: 0 = sin puerta (el marco es la pieza, como siempre), 1 = una puerta,
     * 2 = dos puertas (una abre a la izquierda y otra a la derecha). Las hojas van por dentro del marco principal con
     * 1/8" de luz con el marco y entre ellas; el relleno va dentro de cada hoja (la segunda, en espejo).
     */
    public int doorCount = 0;
    /** Material del marco de las hojas (marco secundario). */
    public String doorProfileName = "PTR Cuad. 1\" x 1\"";
    public String doorDesc = "";
    public String doorGauge = "Cal. 14 (1.90 mm)";
    public double doorSideAIn = 1.0;
    public double doorSideBIn = 1.0;
    public boolean doorEdgeOn = true;
    public boolean doorRound = false;
    public double doorPrice = 0.0;
    /**
     * Escaleras (recta y helicoidal): puerta al inicio (al frente del primer escalon) y/o arriba (al final del ultimo
     * escalon), por dentro de los pasamanos, con 1/8" de luz. El marco de la puerta usa el material de arriba (door*).
     */
    public boolean stairDoorBottom = false;
    public boolean stairDoorTop = false;
    /**
     * Lado de las bisagras de cada puerta de la escalera. Recta: -1 = izquierdo, 1 = derecho (visto subiendo).
     * Helicoidal: 1 = en el poste del pasamanos, -1 = en el tubo central.
     */
    public int stairDoorHingeBottom = -1;
    public int stairDoorHingeTop = -1;
    /** Postes del relleno de la puerta de la escalera (verticales): 0 = automatico (a no mas de 10 cm). */
    public int stairDoorBars = 0;
    /** Material de los postes del relleno de la puerta de la escalera. */
    public String stairDoorInfProfileName = "PTR Cuad. 3/4\" x 3/4\"";
    public String stairDoorInfGauge = "Cal. 18 (1.21 mm)";
    public String stairDoorInfDesc = "";
    public double stairDoorInfSideAIn = 0.75;
    public double stairDoorInfSideBIn = 0.75;
    public boolean stairDoorInfRound = false;
    public boolean stairDoorInfSolera = false;
    public boolean stairDoorInfEdgeOn = true;
    public double stairDoorInfPrice = 0.0;
    public String hubProfileName = "";
    public String hubDesc = "";
    public String hubGauge = "";
    public double hubSideAIn = 1.0;
    public double hubSideBIn = 1.0;
    /** Espesor de la pared (mm) del tubo o del PTR. */
    public double hubWallMm = 1.5;
    /** PTR rectangular: true = la cara ancha queda al frente (la angosta es el ancho del aro). */
    public boolean hubWide = false;
    /** Aro de PTR rolado: diametro exterior (cm). */
    public double hubRingDiamCm = 20.0;
    public double hubPrice = 0.0;
    /** Pieza del centro ya calculada (null = no hay). */
    public HubPiece hubPiece = null;
    public String infillProfileName = "Tubular 1\" x 1\"";
    public String infillGauge = "Cal. 18 (1.21 mm)";
    public String infillMaterialDesc = "PTR Cuadrado 1\" x 1\"";
    public double infillSideAIn = 1.0;
    public double infillSideBIn = 1.0;
    public boolean infillEdgeOn = true;
    public boolean infillRound = false;
    /** true si el material de relleno elegido es una solera. */
    public boolean infillSolera = false;
    public double infillStockLenM = 6.0;
    public double infillStockPrice = 240.0;

    /**
     * Plantilla intercalada de barrotes (todos del mismo material del interior): 0 = no,
     * 1 = un tramo corto y uno largo a cada lado (L C L C L...),
     * 2 = dos cortos al centro y un largo a cada lado (L C C L C C L...).
     * En la posicion "corta" van dos tramos cortos, uno en cada punta (en vertical: uno arriba y uno abajo).
     */
    public int altTemplate = 0;
    /** Largo de cada tramo corto de las plantillas intercaladas (cm, medido desde la cara del marco). */
    public double altShortLenCm = 15.0;
    /** Material alterno (segundo material del pincel intercalado). */
    public String altProfileName = "Tubo Red. Mec. 1\"";
    public String altGauge = "Cal. 18 (1.21 mm)";
    public String altMaterialDesc = "Tubo Redondo Mecánico 1\"";
    public double altSideAIn = 1.0;
    public double altSideBIn = 1.0;
    public boolean altEdgeOn = true;
    public boolean altRound = true;
    public boolean altSolera = false;
    public double altStockPrice = 240.0;
    public double altFaceCm = 2.54;
    public double altDepthCm = 2.54;

    /** Modo de dibujo del pincel para los trazos NUEVOS: 0 = largo, 1 = corto, 2 = cortos intercalados con largos. */
    public int brushPostMode = 0;
    /** Pincel intercalado activo para los trazos NUEVOS. */
    public boolean brushAltOn = false;

    public final List<CustomStroke> customStrokes = new ArrayList<>();
    public int activeStrokeIndex = -1;
    public double brushTiltAdjustDeg = 0.0;
    public int maxAllowedCopiesForActiveStroke = 40;

    /** Radio exterior (cm) de las esquinas del marco con esquinas redondeadas. */
    public double cornerRadiusCm = 10.0;
    /** Inclinacion (grados, de 25 a 45) del pasamanos de escalera. */
    public double stairTiltDeg = 30.0;
    /** Barandal de escalera: cuanto (cm) sobresale hacia abajo el poste de anclaje (con su placa) bajo el marco principal. */
    public double anchorDropCm = 5.0;
    /** Cantidad de postes de anclaje (con los 2 de los extremos). 0 = automatico (separacion cercana a 1.20 m). */
    public int anchorPostCount = 0;
    /** Resultado del calculo: cantidad usada, minimo y maximo permitidos, y separacion (cm) entre postes. */
    public int anchorPostsN = 0;
    public int anchorPostsMin = 0;
    public int anchorPostsMax = 0;
    public double anchorSpacingCm = 0.0;
    /** Postes de anclaje con un material distinto al del resto del marco. */
    public boolean postOther = false;
    public String postProfileName = "";
    public String postGauge = "";
    public String postMaterialDesc = "";
    public double postSideAIn = 1.0;
    public double postSideBIn = 1.0;
    public boolean postEdgeOn = true;
    public boolean postRound = false;
    public double postStockPrice = 0.0;
    /** Medidas (cm) de los postes de anclaje ya calculadas. */
    public double postFaceCm = 2.54;
    public double postDepthCm = 2.54;
    /** Espesor (cm) de la placa de anclaje: 0.635 = 1/4", 1.27 = 1/2". */
    public double plateThickCm = PLATE_THICK_CM;
    /**
     * Escaleras (helicoidal y recta): altura de la escalera, del piso (parte de abajo del tubo, en la helicoidal) a la
     * cara de arriba del ultimo escalon. 0 = dato viejo de la helicoidal (se usa el largo capturado del poste).
     */
    public double stairHeightCm = 0.0;
    /** Escalera recta: ancho total de la escalera (de la cara de afuera de una zanca a la de la otra). */
    public double stairWidthCm = 90.0;
    /** Escalera recta: inclinacion (17° a 45°). */
    public double stairAngleDeg = 35.0;
    /** Escalera recta: material de las zancas (canal en C o PTR de 6" o mas). */
    public String stringerProfileName = "";
    public String stringerGauge = "";
    public String stringerDesc = "";
    /** Zanca: peralte (alto de la cara larga) y ancho de la cara corta (ala), en pulgadas. */
    public double stringerSideAIn = 8.0;
    public double stringerSideBIn = 2.0;
    /** Zanca: espesor de la lamina (mm). */
    public double stringerThickMm = 2.66;
    /** true = canal en C (abierto de un lado); false = PTR (tubo cerrado). */
    public boolean stringerChannel = true;
    /** Canal en C: true = la cara larga (el alma) queda por fuera; false = por dentro (hacia los escalones). */
    public boolean stringerWebOut = true;
    public double stringerPrice = 0.0;
    /**
     * Escalera recta, postes de anclaje bajo las zancas: lado (0 = sin postes, 1 = izquierdo, 2 = derecho, 3 = los
     * dos), cantidad por lado (el primero en el 2o peldaño y el ultimo en el penultimo, repartidos parejo) y los que
     * se borraron uno por uno ("lado:numero;").
     */
    public int stairAnchorSide = 0;
    public int stairAnchorCount = 2;
    public String stairAnchorSkip = "";
    /** Escalera recta, barandal (postes sobre la zanca, barandas y pasamanos): 1 = izquierdo, 2 = derecho, 3 = los dos. */
    public int stairRailSide = 2;
    /** Postes de anclaje del lado derecho (0 = los mismos que del izquierdo, stairAnchorCount). */
    public int stairAnchorCountR = 0;
    /** Postes horizontales a la pared (pincel con linea horizontal): largo de la zanca a la pared (cm). */
    public double stairHPostLenCm = 20.0;
    /** Zanca central quebrada: lo que sigue en horizontal atras del ultimo peldaño (cm). */
    public double stairTopTailCm = 20.0;
    /** Escalera recta: 0 = un tramo; 1/2 = dos tramos en L (derecha / izquierda); 3/4 = dos tramos en U (der. / izq.). */
    public int stairFlights = 0;
    /** Escalera recta (calculado): zancas, peldaños y medidas de la escalera completa. */
    public transient StraightStair.Data straightData = null;
    /** Escalera helicoidal: altura de cada escalon (16 a 22 cm). */
    public double helRiseCm = 19.0;
    /** Escalera helicoidal: parte mas ancha del peldaño (minimo 35 cm). */
    public double helTreadWideCm = 35.0;
    /** Escalera helicoidal: diametro visto desde arriba (150 a 170 cm). */
    public double helDiamCm = 160.0;
    /** Escalera helicoidal: largo del poste central (tubo 4" ced. 40). */
    public double helPoleLenCm = 300.0;
    /** Escalera helicoidal: precio de un tramo del tubo del poste. */
    public double helPolePrice = 0.0;
    /** Escalera helicoidal: inclinacion extra (grados) de los barrotes del peldaño. */
    public double helBarTiltDeg = 0.0;
    /** Escalera helicoidal (calculado): cantidad de peldaños, giro de cada uno y medidas del angulo. */
    public int helSteps = 0;
    public double helStepAngleDeg = 0.0;
    public double helFlangeCm = 0.0;
    public double helLegCm = 0.0;
    public double helThickCm = 0.0;
    /** Escalera helicoidal: largo capturado del poste (de el sale la cantidad de peldaños). 0 = se usa helPoleLenCm. */
    public double helPoleInCm = 0.0;
    /** Escalera helicoidal: cuanto sobresale el tubo arriba del ultimo escalon (cm). 0 = lo que sobre del largo capturado. */
    public double helPoleTopCm = 0.0;
    /** Escalera helicoidal (calculado): mitad del ancho de la punta plana del peldaño (union con el poste). */
    public double helEndHalfCm = 0.0;
    /**
     * Escalera helicoidal: angulo del marco INVERTIDO. false = de siempre (cara ancha arriba, ala angosta colgando);
     * true = cara plana abajo y la pestaña en vertical hacia arriba por la orilla de afuera (forma una charola).
     */
    public boolean helAngleInverted = false;
    /** Escalera helicoidal: el extremo mas ancho del peldaño (el frente) es curvo (siguiendo el diametro) en vez de recto. */
    public boolean helFrontCurved = false;
    /**
     * Escalera helicoidal (calculado): hueco que deja libre la pestaña del angulo visto desde arriba (entre los bordes
     * interiores del marco). Lo que queda debajo de la pestaña no se ve.
     */
    public double[][] helOpenPoly = null;
    /**
     * Escalera helicoidal (calculado): giro entre un peldaño y el siguiente. Es el giro del peldaño menos el traslape
     * que necesitan los postes de union para quedar verticales (sin postes de union = el giro del peldaño).
     */
    public double helTurnDeg = 0.0;

    /** Escalera helicoidal: poste de union en la esquina trasera de cada escalon (une con el escalon de abajo). */
    public boolean helLinkOn = false;
    public String helLinkProfileName = "";
    public String helLinkGauge = "";
    public String helLinkDesc = "";
    public double helLinkSideAIn = 1.0;
    public double helLinkSideBIn = 1.0;
    public boolean helLinkRound = false;
    public boolean helLinkSolera = false;
    public boolean helLinkAngle = false;
    /** Cara ancha al frente y atras (caras angostas a los lados); solo perfiles cuadrados / rectangulares. */
    public boolean helLinkWide = false;
    public double helLinkPrice = 0.0;

    /** Escalera helicoidal: pasamanos (postes que suben de cada escalon, barandas inclinadas y pasamanos rolado). */
    public boolean helRailOn = false;
    /** Altura del pasamanos: de la cara de arriba del escalon a la parte de arriba del pasamanos (cm). */
    public double helRailHeightCm = 90.0;
    /** Cantidad de barandas inclinadas entre el pasamanos y los escalones (0 = solo postes y pasamanos). */
    public int helRailBars = 2;
    /** Material de los postes del pasamanos. */
    public String helPostProfileName = "";
    public String helPostGauge = "";
    public String helPostDesc = "";
    public double helPostSideAIn = 1.0;
    public double helPostSideBIn = 1.0;
    public boolean helPostRound = false;
    public boolean helPostSolera = false;
    public boolean helPostAngle = false;
    /** Cara ancha al frente y atras (caras angostas a los lados); solo perfiles cuadrados / rectangulares. */
    public boolean helPostWide = false;
    public double helPostPrice = 0.0;
    /** Material de las barandas inclinadas (solera = postes enteros por dentro y soleras enteras por fuera). */
    public String helBarProfileName = "";
    public String helBarGauge = "";
    public String helBarDesc = "";
    public double helBarSideAIn = 1.0;
    public double helBarSideBIn = 1.0;
    public boolean helBarRound = false;
    public boolean helBarSolera = false;
    public boolean helBarAngle = false;
    /** Cara ancha al frente y atras (caras angostas a los lados); solo perfiles cuadrados / rectangulares. */
    public boolean helBarWide = true;
    public double helBarPrice = 0.0;
    /** Material del pasamanos rolado en espiral. */
    public String helHandProfileName = "";
    public String helHandGauge = "";
    public String helHandDesc = "";
    public double helHandSideAIn = 1.5;
    public double helHandSideBIn = 1.5;
    public boolean helHandRound = true;
    public boolean helHandSolera = false;
    public boolean helHandAngle = false;
    /** Cara ancha al frente y atras (caras angostas a los lados); solo perfiles cuadrados / rectangulares. */
    public boolean helHandWide = false;
    public double helHandPrice = 0.0;
    /** Tipo de pasamanos: 0 = rolado en espiral, 1 = escalonado con esquinas redondeadas, 2 = escalonado a 45°. */
    public int helHandStyle = 0;
    /** Postes intermedios del pasamanos entre poste y poste de las esquinas (repartidos parejo). */
    public int helMidPosts = 0;

    /**
     * Pintura por seccion: color (indice en PaintColors, 0 = sin pintura), litros y precio por litro. El herrero
     * indica los litros; la app no los calcula. Secciones: marco, interior, poste central, postes de union, postes del
     * pasamanos, barandas inclinadas y pasamanos.
     */
    public int paintFrameColor = 0;
    public double paintFrameLiters = 0.0;
    public double paintFramePrice = 0.0;
    public int paintInfillColor = 0;
    public double paintInfillLiters = 0.0;
    public double paintInfillPrice = 0.0;
    public int paintPoleColor = 0;
    public double paintPoleLiters = 0.0;
    public double paintPolePrice = 0.0;
    public int paintLinkColor = 0;
    public double paintLinkLiters = 0.0;
    public double paintLinkPrice = 0.0;
    public int paintPostColor = 0;
    public double paintPostLiters = 0.0;
    public double paintPostPrice = 0.0;
    public int paintBarColor = 0;
    public double paintBarLiters = 0.0;
    public double paintBarPrice = 0.0;
    public int paintHandColor = 0;
    public double paintHandLiters = 0.0;
    public double paintHandPrice = 0.0;
    /** Calculado: costo de la pintura por color (litros x precio) y su detalle para la lista y el PDF. */
    public double paintColorsCost = 0.0;
    public String paintSummary = "";

    /**
     * Artefactos / aditamentos (solo marco cuadrado / rectangular y de 3 lados). Tipo = indice en Hardware.HINGES /
     * Hardware.LOCKS mas 1 (0 = ninguno). Lado: 0 izquierdo, 1 derecho, 2 arriba, 3 abajo.
     */
    public int hwHingeType = 0;
    public int hwHingeCount = 2;
    public int hwHingeSide = 0;
    /** Distancia de cada esquina del lado a la bisagra mas cercana (cm). */
    public double hwHingeMarginCm = 20.0;
    public double hwHingePrice = 0.0;
    public int hwLockType = 0;
    public int hwLockSide = 1;
    /** Altura del centro de la chapa, medida desde abajo (piso) (cm). */
    public double hwLockHeightCm = 100.0;
    public double hwLockPrice = 0.0;
    /** Calculado: costo de bisagras y chapa, y su acomodo (no se guarda). */
    public double hardwareCost = 0.0;
    public Hardware.Data hwData = null;
    /** Puerta doble del marco rectangular: bisagras / chapa de la segunda hoja (null si no hay). */
    public Hardware.Data hwData2 = null;

    /** Cubo / cajon: fondo (cm, exterior o interior segun "Medida exterior") y tamaño de la puerta (% del hueco). */
    public double cubeDepthCm = 50.0;
    public int cubeDoorPct = 100;
    /** Patas (debajo del marco de abajo, material de los postes): largo en cm; 0 = sin patas. */
    public double cubeLegCm = 0.0;
    /** Soleras alrededor de las patas (por fuera): cantidad y distancia de la de abajo al piso (cm). */
    public int cubeSkirtCount = 0;
    public double cubeSkirtFloorCm = 10.0;
    public String cubeSkirtProfileName = "Solera 1/8\" x 1 1/2\"";
    public String cubeSkirtGauge = "";
    /** Solera: grosor y ancho (pulgadas). */
    public double cubeSkirtThickIn = 0.125;
    public double cubeSkirtWidthIn = 1.5;
    public double cubeSkirtPrice = 0.0;
    /** Resultado del cubo (piezas, puerta y su marco); null en las demas plantillas. */
    public CubeBox.Data cubeData = null;
    /** Cubo: parrilla elevadiza con manivela (artefacto opcional, apagado por defecto). */
    public boolean cubeGrillOn = false;
    /** Altura de la parrilla: de la cara de arriba del marco de arriba del cubo a la parte de abajo de la parrilla (cm). */
    public double cubeGrillHeightCm = 15.0;
    /** Largo de cada PTR de 1" que sube del cubo (pieza completa, cm). */
    public double cubeGrillPostCm = 60.0;
    /** Cantidad de varillas de 1/4" de la parrilla. */
    public int cubeGrillBars = 12;
    /** Cara del cubo que estan viendo los PDF / el editor de cotas: 0 = delantera, 1 = trasera (no se guarda). */
    int cubeViewFace = 0;
    /** Hueco de la cara en turno del cubo para las cotas {minX, minY, maxX, maxY} (no se guarda). */
    double[] cubeWall = null;

    /**
     * Postes de plantillas automaticas (barrotes verticales, horizontales, cruz...) borrados uno por uno con "Borrar":
     * "x,y,angulo;..." (centro de la pieza en cm y angulo en grados). Solo valen mientras no cambie la plantilla
     * (autoDeletedSig); si cambia, se olvidan.
     */
    public String autoDeleted = "";
    public String autoDeletedSig = "";

    /** Escalera helicoidal (calculado): geometria de los postes de union y del pasamanos. No se guarda. */
    public HelicalRail.Data helRailData = null;
    /** Contorno interior (sentido antihorario, centrado) de ARCH / ROUNDED / STAIR_RAIL y cuales aristas son curvas. */
    public double[][] shapeInnerPoly = null;
    public boolean[] shapeInnerCurved = null;
    /** Aristas RECTAS del contorno interior: {x1, y1, x2, y2}. */
    public final List<double[]> shapeStraightWalls = new ArrayList<>();
    /** Espesor vertical (cm) del larguero de abajo: cuanto bajan los postes de anclaje bajo el hueco. */
    public double railVertThickCm = 0.0;
    /** Placas de anclaje (una por poste de anclaje). */
    public final List<Plate> plates = new ArrayList<>();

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
    /** Tramos de otros materiales de relleno (grupos dibujados con un material distinto al vigente). */
    public final List<StockResult> extraStockResults = new ArrayList<>();
    /** Solera "en turno" (la ultima dibujada): indice de su grupo, distancia al marco y si tiene espejo. */
    public int soleraActiveIndex = -1;
    public double soleraDistCm = 0.0;
    public boolean soleraMirrored = false;
    public double totalPurchaseCost;
    public double totalExtrasCost;
    public double totalProjectQuote;

    /** Ancho de cara (cm) de una pieza interior: del material normal o del alterno. */
    public double faceOf(CutPiece p) {
        if (p != null && p.spec != null) return p.spec.faceCm;
        return (p != null && p.alt) ? altFaceCm : infillFaceCm;
    }

    public double depthOf(CutPiece p) {
        if (p != null && p.spec != null) return p.spec.depthCm;
        return (p != null && p.alt) ? altDepthCm : infillDepthCm;
    }

    public boolean roundOf(CutPiece p) {
        if (p != null && p.spec != null) return p.spec.round;
        return (p != null && p.alt) ? altRound : infillRound;
    }

    /** Material del marco de las hojas de la puerta (marco secundario). */
    public MatSpec doorSpec() {
        return MatSpec.make(doorProfileName, doorGauge, doorDesc, doorSideAIn, doorSideBIn, doorEdgeOn, doorRound,
                false, doorPrice, frameStockLenM);
    }

    /** Material de los postes del relleno de la puerta de la escalera. */
    public MatSpec stairDoorInfSpec() {
        return MatSpec.make(stairDoorInfProfileName, stairDoorInfGauge, stairDoorInfDesc, stairDoorInfSideAIn,
                stairDoorInfSideBIn, stairDoorInfEdgeOn, stairDoorInfRound, stairDoorInfSolera, stairDoorInfPrice,
                infillStockLenM);
    }

    /** Material de relleno vigente (el que se congela en cada grupo nuevo). */
    public MatSpec infillSpec() {
        return MatSpec.make(infillProfileName, infillGauge, infillMaterialDesc, infillSideAIn, infillSideBIn,
                infillEdgeOn, infillRound, infillSolera, infillStockPrice, infillStockLenM);
    }

    /** Material de los postes de anclaje: el elegido aparte, o el mismo del marco. */
    public MatSpec postSpec() {
        if (postOther) {
            return MatSpec.make(postProfileName, postGauge, postMaterialDesc, postSideAIn, postSideBIn,
                    postEdgeOn, postRound, false, postStockPrice, frameStockLenM);
        }
        return MatSpec.make(frameProfileName, frameGauge, frameMaterialDesc, frameSideAIn, frameSideBIn,
                frameEdgeOn, frameRound, false, frameStockPrice, frameStockLenM);
    }

    /** Material alterno vigente. */
    public MatSpec altSpec() {
        return MatSpec.make(altProfileName, altGauge, altMaterialDesc, altSideAIn, altSideBIn,
                altEdgeOn, altRound, altSolera, altStockPrice, infillStockLenM);
    }

    /**
     * Cotas de luz editadas por el usuario para el PDF de taller.
     * null = el PDF usa las cotas automaticas (GapDimensions.compute).
     */
    public List<GapDimensions.Gap> pdfGaps = null;

    /** Cubo: cotas editadas de la cara lateral, la trasera y la aerea (null = automaticas). */
    public List<GapDimensions.Gap> pdfGapsSide = null;
    public List<GapDimensions.Gap> pdfGapsBack = null;
    public List<GapDimensions.Gap> pdfGapsTop = null;

    /**
     * Cotas de la hoja "vista general" de la escalera helicoidal editadas por el usuario: {tipo, peldaño}.
     * null = el PDF usa las cotas automaticas (HelicalOverview.defaultDims).
     */
    public List<int[]> pdfOvDims = null;
}
