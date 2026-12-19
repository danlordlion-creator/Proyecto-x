package com.proyectox.herreria;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class GeometryEngine {

    private static final double INCH_TO_CM = 2.54;
    private static final double MIN_CLEAR_GAP_CM = 1.0;

    public static void calculate(ProjectModel m) {
        // Cubo: los calculos siempre parten de la cara delantera (la trasera solo la ven los PDF y el editor de cotas).
        if (m.cubeData != null) CubeBox.useFace(m, 0);
        m.cubeViewFace = 0;
        m.cubeWall = null;
        m.outerSegments.clear();
        m.innerSegments.clear();
        m.cutList.clear();
        m.clearSpacingSecondCm = 0.0;
        m.countsClamped = false;
        m.plates.clear();
        m.shapeInnerPoly = null;
        m.shapeInnerCurved = null;
        m.shapeStraightWalls.clear();
        m.railVertThickCm = 0.0;
        m.helOpenPoly = null;
        m.helRailData = null;
        m.helTurnDeg = 0.0;
        m.cubeData = null;
        m.straightData = null;
        m.hubPiece = null;

        m.frameFaceCm = (m.frameEdgeOn ? m.frameSideBIn : m.frameSideAIn) * INCH_TO_CM;
        m.frameDepthCm = (m.frameEdgeOn ? m.frameSideAIn : m.frameSideBIn) * INCH_TO_CM;

        m.infillFaceCm = m.infillSolera ? m.infillSideBIn * INCH_TO_CM
                : (m.infillEdgeOn ? m.infillSideBIn : m.infillSideAIn) * INCH_TO_CM;
        m.infillDepthCm = m.infillSolera ? m.infillSideAIn * INCH_TO_CM
                : (m.infillEdgeOn ? m.infillSideAIn : m.infillSideBIn) * INCH_TO_CM;

        // Material alterno (pincel intercalado)
        m.altFaceCm = m.altSolera ? m.altSideBIn * INCH_TO_CM
                : (m.altEdgeOn ? m.altSideBIn : m.altSideAIn) * INCH_TO_CM;
        m.altDepthCm = m.altSolera ? m.altSideAIn * INCH_TO_CM
                : (m.altEdgeOn ? m.altSideAIn : m.altSideBIn) * INCH_TO_CM;
        m.extraStockResults.clear();
        m.soleraActiveIndex = -1;
        m.soleraDistCm = 0.0;
        m.soleraMirrored = false;

        double wOut, hOut;
        if (m.shape.isCube()) {
            // Cubo / cajon: postes, marcos de arriba y abajo y puerta (con su lista y su vista de frente).
            CubeBox.build(m);
        } else if (m.shape == ProjectModel.ShapeType.RECTANGLE || m.shape == ProjectModel.ShapeType.STAIR_GUARD) {
            if (m.isOuterMeasure) {
                wOut = Math.max(10.0, m.widthCm);
                hOut = Math.max(10.0, m.heightCm);
            } else {
                wOut = Math.max(10.0, m.widthCm + 2.0 * m.frameFaceCm);
                hOut = Math.max(10.0, m.heightCm + 2.0 * m.frameFaceCm);
            }
            m.innerWidthCm = Math.max(1.0, wOut - 2.0 * m.frameFaceCm);
            m.innerHeightCm = Math.max(1.0, hOut - 2.0 * m.frameFaceCm);
            if (m.shape == ProjectModel.ShapeType.STAIR_GUARD) {
                // Los lados son los postes de anclaje: el ancho interior se mide contra la cara de esos postes.
                m.innerWidthCm = Math.max(1.0, wOut - 2.0 * Math.max(0.3, m.postSpec().faceCm));
            }
            buildRectangle(m, wOut, hOut, false);
            if (m.shape == ProjectModel.ShapeType.STAIR_GUARD) buildGuardEndPosts(m, wOut, hOut);
        } else if (m.shape == ProjectModel.ShapeType.DOOR3) {
            // Puerta: 2 lados + parte superior. Se calcula como un rectangulo al que se le quita la pieza de abajo;
            // el "alto" capturado es el alto real de la puerta (de piso a la parte alta del travesano).
            double f = m.frameFaceCm;
            wOut = m.isOuterMeasure ? Math.max(10.0, m.widthCm) : Math.max(10.0, m.widthCm + 2.0 * f);
            double hDoor = m.isOuterMeasure ? Math.max(10.0, m.heightCm) : Math.max(10.0, m.heightCm + f);
            m.innerWidthCm = Math.max(1.0, wOut - 2.0 * f);
            m.innerHeightCm = Math.max(1.0, hDoor - f);
            buildRectangle(m, wOut, hDoor + f, true);
        } else if (m.shape.isCustomPoly()) {
            buildCustomShape(m);
        } else {
            int n = m.shape.sides;
            double spanOut = m.isOuterMeasure
                    ? Math.max(15.0, m.widthCm)
                    : Math.max(15.0, m.widthCm + 2.0 * m.frameFaceCm);
            m.innerWidthCm = Math.max(2.0, spanOut - 2.0 * m.frameFaceCm);
            m.innerHeightCm = m.innerWidthCm;
            buildRegularPolygon(m, n, spanOut);
        }

        if (m.shape == ProjectModel.ShapeType.STAIR_GUARD) {
            m.railVertThickCm = m.frameFaceCm;
            m.cornerAngleSummary = "Barandal de protección (recto, sin inclinación) | "
                    + (m.cornerAngleSummary == null ? "" : m.cornerAngleSummary);
        }

        if (m.shape.isStepStair()) {
            // Escaleras de peldaños: un peldaño dibujado; se numera y luego se multiplica por la cantidad de peldaños.
            MiterGeometry.buildInnerContours(m);
            PieceNumbering.assign(m);
            if (m.shape.isHelical()) finishHelical(m);
            else finishStraight(m);
        } else if (DoorLeaves.on(m)) {
            // Marco con puertas: las hojas (su marco, bisagras, chapa y el relleno dentro de cada hoja).
            if (m.autoDeleted != null && !m.autoDeleted.isEmpty() && !autoSig(m).equals(m.autoDeletedSig)) {
                m.autoDeleted = "";
                m.autoDeletedSig = "";
            }
            DoorLeaves.build(m);
        } else if (!m.shape.isCube()) {
            // Postes de la plantilla automatica que se borraron uno por uno con "Borrar".
            applyAutoDeleted(m);
            appendCustomStrokes(m, m.innerWidthCm, m.innerHeightCm);
            // Chapa: su base se mide desde la cara interna del marco; las piezas del interior que pasarian por detras
            // de la base se parten o se acortan para topar con ella (antes de calcular tramos y numeracion).
            Hardware.compute(m);
            Hardware.clipInfill(m);
            // Pieza del centro del modo radial (tubo o aro de PTR rolado).
            buildHubPiece(m);
        }

        List<Double> frameCuts = new ArrayList<>();
        List<Double> postCuts = new ArrayList<>();
        List<Double> doorCuts = new ArrayList<>();
        for (ProjectModel.CutPiece cp : m.cutList) {
            if ("Marco".equals(cp.group)) {
                for (int i = 0; i < cp.quantity; i++) {
                    if (cp.doorLeaf > 0) doorCuts.add(cp.lengthCm); // marco de las hojas (su propio material)
                    else if (cp.anchorPost && m.postOther) postCuts.add(cp.lengthCm);
                    else frameCuts.add(cp.lengthCm);
                }
            } else if ("Interior".equals(cp.group) && cp.anchorPost) {
                // Postes de anclaje de en medio: con el material de los postes, o con el del marco si es el mismo.
                for (int i = 0; i < cp.quantity; i++) {
                    if (m.postOther) postCuts.add(cp.lengthCm);
                    else frameCuts.add(cp.lengthCm);
                }
            }
        }
        m.frameStockResult = optimizeStock(
                m,
                "Material de Marco",
                m.frameProfileName + " (" + m.frameGauge + ")",
                frameCuts,
                m.frameStockLenM * 100.0,
                m.frameStockPrice,
                m.kerfMm / 10.0,
                m.minUsableScrapCm
        );

        List<Double> infillCuts = new ArrayList<>();
        List<Double> altCuts = new ArrayList<>();
        java.util.LinkedHashMap<String, List<Double>> extraCuts = new java.util.LinkedHashMap<>();
        java.util.LinkedHashMap<String, ProjectModel.MatSpec> extraSpecs = new java.util.LinkedHashMap<>();
        String infillKey = m.infillSpec().key();
        String altKey = m.altSpec().key();
        for (ProjectModel.CutPiece cp : m.cutList) {
            if ("Interior".equals(cp.group) && !cp.anchorPost) {
                String k = cp.spec != null ? cp.spec.key() : (cp.alt ? altKey : infillKey);
                for (int i = 0; i < cp.quantity; i++) {
                    if (!cp.alt && k.equals(infillKey)) {
                        infillCuts.add(cp.lengthCm);
                    } else if (cp.alt && k.equals(altKey)) {
                        altCuts.add(cp.lengthCm);
                    } else {
                        String ek = (cp.alt ? "A|" : "I|") + k;
                        List<Double> lst = extraCuts.get(ek);
                        if (lst == null) {
                            lst = new ArrayList<>();
                            extraCuts.put(ek, lst);
                            extraSpecs.put(ek, cp.spec != null ? cp.spec : (cp.alt ? m.altSpec() : m.infillSpec()));
                        }
                        lst.add(cp.lengthCm);
                    }
                }
            }
        }
        if (!infillCuts.isEmpty()) {
            m.infillStockResult = optimizeStock(
                    m,
                    "Material Interior / Protectores",
                    m.infillProfileName + " (" + m.infillGauge + ")",
                    infillCuts,
                    m.infillStockLenM * 100.0,
                    m.infillStockPrice,
                    m.kerfMm / 10.0,
                    m.minUsableScrapCm
            );
        } else {
            m.infillStockResult = null;
        }

        if (!altCuts.isEmpty()) {
            m.altStockResult = optimizeStock(
                    m,
                    "Material alterno (intercalado)",
                    m.altProfileName + " (" + m.altGauge + ")",
                    altCuts,
                    m.infillStockLenM * 100.0,
                    m.altStockPrice,
                    m.kerfMm / 10.0,
                    m.minUsableScrapCm
            );
        } else {
            m.altStockResult = null;
        }

        for (java.util.Map.Entry<String, List<Double>> en : extraCuts.entrySet()) {
            ProjectModel.MatSpec sx = extraSpecs.get(en.getKey());
            m.extraStockResults.add(optimizeStock(
                    m,
                    en.getKey().startsWith("A|") ? "Material alterno (otro)" : "Material Interior (otro)",
                    sx.profileName + " (" + sx.gauge + ")",
                    en.getValue(),
                    sx.stockLenM * 100.0,
                    sx.stockPrice,
                    m.kerfMm / 10.0,
                    m.minUsableScrapCm
            ));
        }
        if (!postCuts.isEmpty()) {
            ProjectModel.MatSpec psx = m.postSpec();
            m.extraStockResults.add(optimizeStock(
                    m,
                    m.shape.isCube() ? "Postes de las esquinas" : "Postes de anclaje",
                    psx.profileName + " (" + psx.gauge + ")",
                    postCuts,
                    m.frameStockLenM * 100.0,
                    m.postStockPrice,
                    m.kerfMm / 10.0,
                    m.minUsableScrapCm
            ));
        }
        if (!doorCuts.isEmpty()) {
            m.extraStockResults.add(optimizeStock(
                    m,
                    DoorLeaves.count(m) == 2 ? "Marco de las puertas" : "Marco de la puerta",
                    m.doorProfileName + " (" + m.doorGauge + ")",
                    doorCuts,
                    m.frameStockLenM * 100.0,
                    m.doorPrice,
                    m.kerfMm / 10.0,
                    m.minUsableScrapCm
            ));
        }
        if (m.shape.isCube() && m.cubeData != null && !m.cubeData.skirtCuts.isEmpty()) {
            m.extraStockResults.add(optimizeStock(
                    m,
                    "Solera alrededor de las patas",
                    m.cubeSkirtProfileName + " (" + m.cubeSkirtGauge + ")",
                    m.cubeData.skirtCuts,
                    m.frameStockLenM * 100.0,
                    m.cubeSkirtPrice,
                    m.kerfMm / 10.0,
                    m.minUsableScrapCm
            ));
        }
        if (m.shape.isStraightStair() && m.straightData != null && m.straightData.stringerLen > 0.0) {
            List<Double> zc = new ArrayList<>(m.straightData.beamStock);
            m.extraStockResults.add(optimizeStock(
                    m,
                    m.straightData.triCount > 0 ? "Zancas y triángulos" : "Zancas",
                    StraightStair.stringerName(m),
                    zc,
                    m.frameStockLenM * 100.0,
                    m.stringerPrice,
                    m.kerfMm / 10.0,
                    m.minUsableScrapCm
            ));
        }
        if (m.shape.isStraightStair() && m.straightData != null) {
            // Postes de anclaje, postes verticales y barandal.
            for (HelicalRail.Stock hs : m.straightData.stocks) {
                if (hs.pieces.isEmpty()) continue;
                m.extraStockResults.add(optimizeStock(
                        m,
                        hs.title,
                        hs.profileDesc,
                        hs.pieces,
                        hs.stockLenCm,
                        hs.price,
                        m.kerfMm / 10.0,
                        m.minUsableScrapCm
                ));
            }
        }
        if (m.shape.isHelical()) {
            List<Double> poleCuts = new ArrayList<>();
            poleCuts.add(m.helPoleLenCm);
            m.extraStockResults.add(optimizeStock(
                    m,
                    "Poste central (tubo)",
                    "Tubo Red. Ced. 4\" (Cédula 40, Ø ext. 4.500\")",
                    poleCuts,
                    m.frameStockLenM * 100.0,
                    m.helPolePrice,
                    m.kerfMm / 10.0,
                    m.minUsableScrapCm
            ));
            if (m.helRailData != null) {
                // Postes de union, postes del pasamanos, barandas inclinadas y pasamanos rolado.
                for (HelicalRail.Stock hs : m.helRailData.stocks) {
                    if (hs.pieces.isEmpty()) continue;
                    m.extraStockResults.add(optimizeStock(
                            m,
                            hs.title,
                            hs.profileDesc,
                            hs.pieces,
                            hs.stockLenCm,
                            hs.price,
                            m.kerfMm / 10.0,
                            m.minUsableScrapCm
                    ));
                }
            }
        }
        if (m.hubPiece != null) {
            List<Double> hubCuts = new ArrayList<>();
            hubCuts.add(hubCutLen(m));
            m.extraStockResults.add(optimizeStock(
                    m,
                    m.hubPiece.type == 1 ? "Tubo del centro (radial)" : "Aro de PTR rolado del centro (radial)",
                    m.hubProfileName + " (" + m.hubGauge + ")",
                    hubCuts,
                    m.frameStockLenM * 100.0,
                    m.hubPrice,
                    m.kerfMm / 10.0,
                    m.minUsableScrapCm
            ));
        }
        double extraCost = 0.0;
        for (ProjectModel.StockResult xr : m.extraStockResults) extraCost += xr.purchaseCost;

        m.totalPurchaseCost = m.frameStockResult.purchaseCost +
                (m.infillStockResult != null ? m.infillStockResult.purchaseCost : 0.0) +
                (m.altStockResult != null ? m.altStockResult.purchaseCost : 0.0) + extraCost;
        // Pintura por color (litros x precio por litro que indique el herrero) se suma a la pintura de siempre.
        PaintColors.compute(m);
        // Bisagras y chapa (solo marco cuadrado / rectangular y de 3 lados): piezas compradas.
        Hardware.compute(m);
        // Escaleras: bisagras y chapa de sus puertas (al inicio y / o arriba).
        if (m.shape.isStepStair()) m.hardwareCost += StairDoor.hardwareCost(StairDoor.of(m));
        m.totalExtrasCost = m.consumablesCost + m.laborCost + m.paintCost + m.paintColorsCost + m.hardwareCost;
        m.totalProjectQuote = m.totalPurchaseCost + m.totalExtrasCost;

        // Cortes reales (ingletes) de cada pieza y numeracion; no cambia largos ni costos.
        if (!m.shape.isStepStair() && !m.shape.isCube()) {
            MiterGeometry.buildInnerContours(m);
            PieceNumbering.assign(m);
            addPlateRows(m);
        }

        // Bisagras, chapa y base para la chapa al final de la lista (con su propia clave).
        Hardware.addCutRows(m);
        addHubRow(m);

        if (m.shape == ProjectModel.ShapeType.CIRCLE && !m.outerSegments.isEmpty()) {
            // El aro es una sola pieza curvada: un unico numero "M1" en el dibujo y en la lista.
            m.outerSegments.get(0).number = 1;
            m.outerSegments.get(0).label = "M1";
            for (ProjectModel.CutPiece cp : m.cutList) {
                if ("Marco".equals(cp.group)) {
                    cp.number = 1;
                    cp.label = "M1";
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Material alterno: piezas por material, plantillas intercaladas (tramos cortos) y alternancia desde el centro
    // ------------------------------------------------------------------

    // ------------------------------------------------------------------
    // Barandal de escalera: postes de anclaje de inicio y final (reemplazan los lados del marco)
    // ------------------------------------------------------------------

    private static String plateThickLabel(ProjectModel m) {
        return m.plateThickCm > 1.0 ? "1/2\" (12.70 mm)" : "1/4\" (6.35 mm)";
    }

    private static String plateThickName(ProjectModel m) {
        return m.plateThickCm > 1.0 ? "1/2\"" : "1/4\"";
    }

    /** Placa bajo un poste del marco (poste de inicio / final): x1,y1 del poste = pie del poste. */
    private static void addFramePostPlate(ProjectModel m, ProjectModel.CutPiece post) {
        ProjectModel.Plate pl = new ProjectModel.Plate();
        pl.cx = post.x1;
        pl.cy = post.y1;
        pl.widthCm = Math.max(0.3, m.frameFaceCm) + 2.0 * ProjectModel.PLATE_OVERHANG_CM;
        pl.depthCm = Math.max(0.3, m.frameDepthCm) + 2.0 * ProjectModel.PLATE_OVERHANG_CM;
        pl.thickCm = m.plateThickCm;
        m.plates.add(pl);
    }

    /**
     * Barandal de proteccion recto: postes de anclaje al inicio y al final (reemplazan los lados del marco) y, entre
     * ellos, los que hagan falta (separacion cercana a 1.20 m); los largueros de arriba y de abajo llegan a tope
     * por la cara interior de cada poste. Los postes sobresalen por abajo "anchorDropCm" junto con su placa.
     */
    private static void buildGuardEndPosts(ProjectModel m, double wOut, double hOut) {
        m.outerSegments.clear();
        for (int i = m.cutList.size() - 1; i >= 0; i--) {
            if ("Marco".equals(m.cutList.get(i).group)) m.cutList.remove(i);
        }
        buildPostedFrame(m, wOut, hOut, 0.0);
    }

    private static void addPostPlate(ProjectModel m, double cx, double cy, double face, double depth) {
        ProjectModel.Plate pl = new ProjectModel.Plate();
        pl.cx = cx;
        pl.cy = cy;
        pl.widthCm = Math.max(0.3, face) + 2.0 * ProjectModel.PLATE_OVERHANG_CM;
        pl.depthCm = Math.max(0.3, depth) + 2.0 * ProjectModel.PLATE_OVERHANG_CM;
        pl.thickCm = m.plateThickCm;
        m.plates.add(pl);
    }

    /** Tapa (1/8") sobre la punta de un poste de anclaje: no se ve el hueco del tubo. */
    public static final double POST_CAP_THICK_CM = 0.3175;

    private static void addPostCap(ProjectModel m, double cx, double top, double face, double depth) {
        ProjectModel.Plate pl = new ProjectModel.Plate();
        pl.cap = true;
        pl.cx = cx;
        pl.cy = top + POST_CAP_THICK_CM;
        pl.widthCm = Math.max(0.3, face);
        pl.depthCm = Math.max(0.3, depth);
        pl.thickCm = POST_CAP_THICK_CM;
        m.plates.add(pl);
    }

    /**
     * Marco de barandal / pasamanos con postes de anclaje. th = inclinacion en grados (0 = recto).
     * wx = ancho exterior (horizontal) entre las caras de afuera de los postes de los extremos; hv = alto (a plomo).
     * Postes: 2 en los extremos + los de en medio. Cantidad automatica = la que deja la separacion mas cercana a
     * 1.20 m (nunca mas de 2.00 m entre postes); el boton +/- la mueve dentro de ese rango, siempre con los 2 extremos.
     * Largueros: a tope contra la cara interior de cada poste. Postes: corte recto arriba (con tapa) y abajo (con placa).
     */
    private static void buildPostedFrame(ProjectModel m, double wx, double hv, double th) {
        double f = m.frameFaceCm;
        double rad = Math.toRadians(th);
        double cs = Math.cos(rad);
        double tn = Math.tan(rad);
        double e = f / cs;
        ProjectModel.MatSpec ps = m.postSpec();
        double fp = Math.max(0.3, ps.faceCm);
        double dp = Math.max(0.3, ps.depthCm);
        m.postFaceCm = fp;
        m.postDepthCm = dp;
        double d = Math.max(0.0, m.anchorDropCm);
        double rise = wx * tn;
        double x0 = -wx / 2.0;
        double y0 = -(hv + rise) / 2.0;

        double span = Math.max(1.0, wx - fp);
        int nMin = Math.max(2, (int) Math.ceil(span / 200.0 - 1e-9) + 1);
        int nMax = Math.max(nMin, (int) Math.floor(span / 120.0 + 1e-9) + 1);
        int n = (m.anchorPostCount > 0) ? Math.max(nMin, Math.min(nMax, m.anchorPostCount)) : nMax;
        m.anchorPostsN = n;
        m.anchorPostsMin = nMin;
        m.anchorPostsMax = nMax;
        m.anchorSpacingCm = span / (n - 1);

        String dRail = String.format(Locale.US,
                "Ext. A/B: %.1f° tubo (%.1f° tronz.) [Largueros entre postes, a tope por la cara interior del poste]",
                90.0 - th, th);
        String dPost = "Ext. inf.: 90.0° tubo (0.0° tronz.), apoya en su placa | Ext. sup.: 90.0° tubo (0.0° tronz.), se tapa con su tapa [Poste de anclaje]";

        List<double[]> endRows = new ArrayList<>();
        List<ProjectModel.CutPiece> midPosts = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double t = (n == 1) ? 0.0 : (double) i / (n - 1);
            double xc = x0 + fp / 2.0 + t * span;
            double foot = y0 + t * wx * tn - d;
            double top = y0 + hv + (xc + fp / 2.0 - x0) * tn;
            double len = Math.max(1.0, top - foot);
            double[][] cont = {{xc - fp / 2.0, foot}, {xc + fp / 2.0, foot}, {xc + fp / 2.0, top}, {xc - fp / 2.0, top}};
            boolean isEnd = (i == 0 || i == n - 1);
            if (isEnd) {
                ProjectModel.CutPiece pp = makeStraightPiece(m, len, dPost, xc, foot, xc, top, cont);
                pp.profileName = ps.profileName;
                if (m.postOther) pp.spec = ps;
                pp.anchorPost = true;
                m.outerSegments.add(pp);
                boolean found = false;
                for (double[] r : endRows) {
                    if (Math.abs(r[0] - len) < 0.005) {
                        r[1] += 1.0;
                        found = true;
                    }
                }
                if (!found) endRows.add(new double[]{len, 1.0});
            } else {
                ProjectModel.CutPiece ip = new ProjectModel.CutPiece("Interior", ps.profileName, 1, len, dPost, xc, foot, xc, top);
                ip.spec = ps;
                ip.anchorPost = true;
                ip.fixedContour = true;
                ip.contour2D = cont;
                m.innerSegments.add(ip);
                midPosts.add(ip);
                ProjectModel.CutPiece row = new ProjectModel.CutPiece("Interior", ps.profileName, 1, len, dPost, 0, 0, 0, 0);
                row.spec = ps;
                row.anchorPost = true;
                m.cutList.add(row);
            }
            addPostPlate(m, xc, foot, fp, dp);
            addPostCap(m, xc, top, fp, dp);
        }

        // Largueros entre postes (a tope contra la cara interior de cada poste).
        double railLen = 0.0;
        for (int i = 0; i < n - 1; i++) {
            double t0 = (double) i / (n - 1);
            double t1 = (double) (i + 1) / (n - 1);
            double xa = x0 + fp / 2.0 + t0 * span + fp / 2.0;
            double xb = x0 + fp / 2.0 + t1 * span - fp / 2.0;
            railLen = Math.max(1.0, (xb - xa) / cs);
            double yBa = y0 + (xa - x0) * tn;
            double yBb = y0 + (xb - x0) * tn;
            double yTa = y0 + hv + (xa - x0) * tn;
            double yTb = y0 + hv + (xb - x0) * tn;
            m.outerSegments.add(makeStraightPiece(m, railLen, dRail, xa, yBa + e / 2.0, xb, yBb + e / 2.0,
                    new double[][]{{xa, yBa}, {xb, yBb}, {xb, yBb + e}, {xa, yBa + e}}));
            m.outerSegments.add(makeStraightPiece(m, railLen, dRail, xb, yTb - e / 2.0, xa, yTa - e / 2.0,
                    new double[][]{{xa, yTa}, {xb, yTb}, {xb, yTb - e}, {xa, yTa - e}}));
        }
        addFrameRow(m, 2 * (n - 1), railLen, dRail);
        for (double[] r : endRows) {
            ProjectModel.CutPiece row = new ProjectModel.CutPiece("Marco", ps.profileName, (int) Math.round(r[1]), r[0], dPost, 0, 0, 0, 0);
            if (m.postOther) row.spec = ps;
            row.anchorPost = true;
            m.cutList.add(row);
        }

        // Si el relleno es de plantilla, un barrote vertical que cae justo sobre un poste de en medio se quita.
        if (!midPosts.isEmpty()) removeBarsUnderPosts(m, midPosts);

        double xi0 = x0 + fp;
        double xi1 = x0 + wx - fp;
        double[] A2 = {xi0, y0 + (xi0 - x0) * tn + e};
        double[] B2 = {xi1, y0 + (xi1 - x0) * tn + e};
        double[] C2 = {xi1, y0 + hv + (xi1 - x0) * tn - e};
        double[] D2 = {xi0, y0 + hv + (xi0 - x0) * tn - e};
        m.innerWidthCm = Math.max(1.0, xi1 - xi0);
        m.innerHeightCm = Math.max(1.0, C2[1] - A2[1]);

        String what = (th > 0.01) ? String.format(Locale.US, "Pasamanos inclinado %.0f° | ", th) : "";
        m.cornerAngleSummary = String.format(Locale.US,
                "%s%d postes de anclaje (sep. %s), sobresalen %s, con placa y tapa | Largueros a tope por la cara interior de los postes | Tubo: %.1f° (Tronz.: %.1f°)",
                what, n, fmtLen(m, m.anchorSpacingCm), fmtLen(m, d), 90.0 - th, th);

        if (th > 0.01) {
            List<double[]> v = new ArrayList<>();
            List<Boolean> cv = new ArrayList<>();
            v.add(A2);
            v.add(B2);
            v.add(C2);
            v.add(D2);
            for (int i = 0; i < 4; i++) cv.add(false);
            finishPoly(m, v, cv);
        }
    }

    // ------------------------------------------------------------------
    // Borrar postes de la plantilla automatica uno por uno
    // ------------------------------------------------------------------

    /** Firma de la plantilla automatica: si cambia algo de esto, los postes se acomodan distinto y lo borrado se olvida. */
    static String autoSig(ProjectModel m) {
        return String.format(Locale.US, "%s|%s|%d|%d|%b|%d|%.2f|%.2f|%.2f|%b|%.3f|%.3f|%.3f|%.3f|%.2f|%.2f|%b|%.2f|%d",
                m.shape, m.infillType, m.infillCount, m.secondCount, m.enableSecondDirection, m.altTemplate,
                m.altShortLenCm, m.widthCm, m.heightCm, m.isOuterMeasure, m.frameFaceCm, m.infillFaceCm, m.altFaceCm,
                m.frameDepthCm, m.cornerRadiusCm, m.stairTiltDeg, m.frameMitreCut, m.centerHubDiameterCm,
                m.anchorPostCount)
                // Con pieza en el centro los postes del modo radial cambian de largo (sin pieza, la firma de siempre).
                + (hubPieceOuterR(m) > 0.0 ? String.format(Locale.US, "|hub%.2f", hubPieceOuterR(m)) : "")
                // Con puertas la plantilla va dentro de cada hoja.
                + (DoorLeaves.on(m) ? String.format(Locale.US, "|door%d|%.3f", m.doorCount, DoorLeaves.faceCm(m)) : "");
    }

    /** Clave de un poste de la plantilla: su centro (cm) y su angulo (grados, 0 a 180). */
    static String autoKey(ProjectModel.CutPiece p) {
        double ang = Math.toDegrees(Math.atan2(p.y2 - p.y1, p.x2 - p.x1));
        ang = ((ang % 180.0) + 180.0) % 180.0;
        return String.format(Locale.US, "%.2f,%.2f,%.1f", (p.x1 + p.x2) / 2.0, (p.y1 + p.y2) / 2.0, ang);
    }

    /** Quita los postes de la plantilla automatica que se borraron uno por uno (del dibujo y de la lista). */
    private static void applyAutoDeleted(ProjectModel m) {
        if (m.autoDeleted == null || m.autoDeleted.isEmpty()) return;
        if (!autoSig(m).equals(m.autoDeletedSig)) {
            // La plantilla cambio (cantidad, medidas, material...): lo borrado ya no aplica.
            m.autoDeleted = "";
            m.autoDeletedSig = "";
            return;
        }
        removeAutoDeleted(m);
    }

    /** Quita de m.innerSegments (y de la lista) los postes de la plantilla cuyas claves estan en m.autoDeleted. */
    static void removeAutoDeleted(ProjectModel m) {
        if (m.autoDeleted == null || m.autoDeleted.isEmpty()) return;
        List<double[]> keys = new ArrayList<>();
        for (String t : m.autoDeleted.split(";")) {
            String[] v = t.trim().split(",");
            if (v.length != 3) continue;
            try {
                keys.add(new double[]{Double.parseDouble(v[0]), Double.parseDouble(v[1]), Double.parseDouble(v[2])});
            } catch (NumberFormatException ignored) {
                // dato viejo: se ignora
            }
        }
        for (int i = m.innerSegments.size() - 1; i >= 0; i--) {
            ProjectModel.CutPiece b = m.innerSegments.get(i);
            if (b.anchorPost || b.solera || b.sourceStrokeIndex >= 0) continue;
            double len = Math.hypot(b.x2 - b.x1, b.y2 - b.y1);
            if (len < 0.1) continue;
            double ang = ((Math.toDegrees(Math.atan2(b.y2 - b.y1, b.x2 - b.x1)) % 180.0) + 180.0) % 180.0;
            boolean hit = false;
            for (double[] k : keys) {
                double da = Math.abs(ang - k[2]);
                da = Math.min(da, 180.0 - da);
                if (da > 2.0) continue;
                if (distPointSeg(k[0], k[1], new double[]{b.x1, b.y1}, new double[]{b.x2, b.y2}) < 0.3) {
                    hit = true;
                    break;
                }
            }
            if (!hit) continue;
            for (int k = m.cutList.size() - 1; k >= 0; k--) {
                ProjectModel.CutPiece r = m.cutList.get(k);
                if ("Interior".equals(r.group) && !r.anchorPost && r.alt == b.alt
                        && Math.abs(r.lengthCm - b.lengthCm) < 0.06 && r.quantity > 0) {
                    r.quantity--;
                    if (r.quantity <= 0) m.cutList.remove(k);
                    m.innerSegments.remove(i);
                    break;
                }
            }
        }
    }

    /** Quita los barrotes verticales de plantilla (no de pincel) que quedarian encimados en un poste de en medio. */
    private static void removeBarsUnderPosts(ProjectModel m, List<ProjectModel.CutPiece> posts) {
        for (int i = m.innerSegments.size() - 1; i >= 0; i--) {
            ProjectModel.CutPiece b = m.innerSegments.get(i);
            if (b.anchorPost || b.solera || b.sourceStrokeIndex >= 0) continue;
            if (Math.abs(b.x2 - b.x1) > 0.3 || Math.abs(b.y2 - b.y1) < 1.0) continue;
            double bx = (b.x1 + b.x2) / 2.0;
            boolean hit = false;
            for (ProjectModel.CutPiece p : posts) {
                if (Math.abs(bx - p.x1) < (m.faceOf(b) + m.faceOf(p)) / 2.0 + 0.3) hit = true;
            }
            if (!hit) continue;
            m.innerSegments.remove(i);
            for (int k = m.cutList.size() - 1; k >= 0; k--) {
                ProjectModel.CutPiece r = m.cutList.get(k);
                if ("Interior".equals(r.group) && !r.anchorPost && r.alt == b.alt
                        && Math.abs(r.lengthCm - b.lengthCm) < 0.06 && r.quantity > 0) {
                    r.quantity--;
                    if (r.quantity <= 0) m.cutList.remove(k);
                    break;
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Escalera helicoidal: un peldaño (marco de angulo + interior) x N peldaños, poste central y placa
    // ------------------------------------------------------------------

    /** Poste central: tubo de 4" cedula 40 (diametro exterior 4.500"). */
    public static final double HEL_POLE_OD_CM = 11.43;
    public static final double HEL_POLE_WALL_MM = 6.02;
    /** La placa de anclaje del poste sobresale 4" a cada lado del tubo. */
    public static final double HEL_PLATE_OVERHANG_CM = 10.16;

    private static double gaugeMm(String gauge, double def) {
        if (gauge != null) {
            java.util.regex.Matcher mt = java.util.regex.Pattern.compile("\\(([0-9]+(?:\\.[0-9]+)?) mm\\)").matcher(gauge);
            if (mt.find()) {
                try {
                    return Double.parseDouble(mt.group(1));
                } catch (Exception ignored) {
                    // se usa el valor por defecto
                }
            }
        }
        return def;
    }

    private static double[][] mirrorRev(double[][] c) {
        int n = c.length;
        double[][] o = new double[n][];
        for (int i = 0; i < n; i++) o[i] = new double[]{-c[n - 1 - i][0], c[n - 1 - i][1]};
        return o;
    }

    /** Dibuja UN peldaño en planta (centro del giro = origen, radio hacia +Y). */
    private static void buildHelicalStep(ProjectModel m) {
        double rise = Math.max(16.0, Math.min(22.0, m.helRiseCm));
        double diam = Math.max(150.0, Math.min(170.0, m.helDiamCm));
        double R = diam / 2.0;
        double wide = Math.max(35.0, m.helTreadWideCm);
        wide = Math.min(wide, R);
        m.helRiseCm = rise;
        m.helDiamCm = diam;
        m.helTreadWideCm = Math.max(35.0, m.helTreadWideCm);
        double half = Math.asin(Math.min(0.9, wide / (2.0 * R)));
        double s = Math.sin(half);
        double c = Math.cos(half);
        double tn = Math.tan(half);
        m.helStepAngleDeg = Math.toDegrees(2.0 * half);
        double poleLen;
        if (m.stairHeightCm > 0.0) {
            // Altura de la escalera: del piso (parte de abajo del tubo) a la cara del ultimo escalon. Los escalones se
            // reparten parejo (lo mas cerca de la altura de escalon capturada, de 16 a 22 cm) para que el ultimo
            // quede justo a esa altura. El tubo llega a la cara del ultimo escalon y sobresale lo que se indique.
            double hgt = Math.max(16.0, m.stairHeightCm);
            m.helSteps = StraightStair.stepCount(hgt, rise);
            rise = hgt / m.helSteps;
            m.helRiseCm = rise;
            poleLen = Math.max(rise, hgt - m.plateThickCm + Math.max(0.0, m.helPoleTopCm));
        } else {
            // Dato viejo (sin altura): la cantidad de escalones sale del largo capturado del poste.
            double poleIn = Math.max(rise, m.helPoleInCm > 0.0 ? m.helPoleInCm : m.helPoleLenCm);
            if (m.helPoleInCm > 0.0) m.helPoleInCm = poleIn;
            m.helSteps = Math.max(1, (int) Math.floor(poleIn / rise + 1e-9));
            poleLen = poleIn;
            if (m.helPoleTopCm > 0.0) {
                // Solo la parte de arriba: el tubo sobresale esa medida arriba de la cara del ultimo escalon
                // (el tubo arranca arriba de su placa; las alturas se miden desde el piso).
                poleLen = Math.max(rise, m.helSteps * rise - m.plateThickCm + m.helPoleTopCm);
            }
        }
        m.helPoleLenCm = poleLen;
        double rho = HEL_POLE_OD_CM / 2.0;

        // Angulo del marco: el lado mas ancho va hacia arriba (para pisar); el angosto cuelga hacia abajo.
        double fl = Math.max(m.frameSideAIn, m.frameSideBIn) * INCH_TO_CM;
        double leg = Math.min(m.frameSideAIn, m.frameSideBIn) * INCH_TO_CM;
        double tl = gaugeMm(m.frameGauge, 3.0) / 10.0;
        m.helFlangeCm = fl;
        m.helLegCm = leg;
        m.helThickCm = tl;
        m.frameFaceCm = fl;
        m.frameDepthCm = leg;

        double yc = R * c;
        double yi = yc - fl;
        // Union al poste: punta PLANA (ya no termina en punta). Los dos lados bajan hasta una base recta que se apoya
        // en el tubo central (y = rho) y se juntan sobre la linea de centro (x = 0) en un tramo recto, sin traslaparse.
        double yB = rho;
        double hb = fl;
        double dxS = s;
        double dyS = c;
        for (int it = 0; it < 12; it++) {
            double ex = R * s - hb;
            double ey = yc - yB;
            double el = Math.max(1e-6, Math.hypot(ex, ey));
            dxS = ex / el;
            dyS = ey / el;
            // La union sobre la linea de centro mide lo mismo que la pestaña del angulo.
            hb = Math.max(0.5, Math.min(R * s - 0.5, fl * (1.0 - dxS) / Math.max(1e-6, dyS)));
        }
        double exF = R * s - hb;
        double eyF = yc - yB;
        double elF = Math.max(1e-6, Math.hypot(exF, eyF));
        dxS = exF / elF;
        dyS = eyF / elF;
        m.helEndHalfCm = hb;
        double nx = -dyS;
        double ny = dxS;
        // Borde de adentro de cada lado (a lo ancho de la pestaña).
        double ix0 = hb + fl * nx;
        double iy0 = yB + fl * ny;
        // Esquinas del frente: inglete a la bisectriz (de la esquina exterior a donde se cruzan los bordes de adentro).
        boolean curved = m.helFrontCurved;
        double xIn = ix0 + ((yi - iy0) / dyS) * dxS;
        double yInC = yi;
        if (curved) {
            // Frente curvo: el borde de adentro de la pestaña es un arco de radio R - pestaña; la esquina de adentro
            // es donde ese arco cruza el borde de adentro del lado.
            double rIn = Math.max(1.0, R - fl);
            double bq = ix0 * dxS + iy0 * dyS;
            double cq = ix0 * ix0 + iy0 * iy0 - rIn * rIn;
            double disc = bq * bq - cq;
            if (disc > 0.0) {
                double tq = -bq + Math.sqrt(disc);
                xIn = ix0 + tq * dxS;
                yInC = iy0 + tq * dyS;
            }
        }
        double ySeam = (dxS > 1e-6) ? iy0 + (-ix0 / dxS) * dyS : yi - 0.1;
        ySeam = Math.max(yB + 0.05, Math.min(Math.min(yi, yInC) - 0.1, ySeam));
        double[][] cRight = {{0.0, yB}, {hb, yB}, {R * s, yc}, {xIn, yInC}, {0.0, ySeam}};
        double[][] cLeft = mirrorRev(cRight);
        double lenSide = Math.max(1.0, elF);
        double sideDeg = Math.toDegrees(Math.asin(Math.max(0.0, Math.min(1.0, dxS))));
        // Grado ideal de cada esquina = mitad del angulo de la esquina (frente recto: 90° - inclinacion del lado;
        // frente curvo: angulo entre el lado y la tangente del arco en la esquina).
        double tubF = (90.0 - sideDeg) / 2.0;
        double aInC = Math.atan2(xIn, yInC);
        int arcK = Math.max(8, (int) Math.ceil(Math.toDegrees(2.0 * half) / 3.0));
        double[][] arcOut = new double[arcK + 1][];
        double[][] arcIn = new double[arcK + 1][];
        double[][] cFront;
        double lenFront;
        if (curved) {
            double dotC = (-dxS) * (-Math.cos(half)) + (-dyS) * Math.sin(half);
            tubF = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, dotC)))) / 2.0;
            double rInA = Math.hypot(xIn, yInC);
            for (int k = 0; k <= arcK; k++) {
                double ao = -half + 2.0 * half * k / arcK;
                double ai = -aInC + 2.0 * aInC * k / arcK;
                arcOut[k] = new double[]{R * Math.sin(ao), R * Math.cos(ao)};
                arcIn[k] = new double[]{rInA * Math.sin(ai), rInA * Math.cos(ai)};
            }
            cFront = new double[2 * (arcK + 1)][];
            for (int k = 0; k <= arcK; k++) {
                cFront[k] = arcIn[k];
                cFront[arcK + 1 + k] = arcOut[arcK - k];
            }
            lenFront = R * 2.0 * half;
        } else {
            cFront = new double[][]{{-xIn, yi}, {xIn, yi}, {R * s, yc}, {-R * s, yc}};
            lenFront = 2.0 * R * s;
        }
        // Punta plana: base recta (contra el tubo) y union con el otro lado sobre la linea de centro.
        double tubB = 90.0 - sideDeg;
        double tubC = sideDeg;
        String dSide = String.format(Locale.US,
                "Ext. A (centro, punta plana contra el tubo): base recta %.1f° tubo (%.1f° tronz.) y unión con el otro lado sobre la línea de centro %.1f° tubo (%.1f° tronz.), juntos sin traslapar | Ext. B (esquina del frente): %.1f° tubo (%.1f° tronz.), inglete [Lados del peldaño]",
                tubB, 90.0 - tubB, tubC, 90.0 - tubC, tubF, 90.0 - tubF);
        String dFront = curved
                ? String.format(Locale.US,
                "Frente CURVO: ángulo rolado (curvado) a radio exterior %s, barrido %.1f°, con la pestaña ancha en el plano del peldaño | Largo por la orilla de afuera | Ext. A/B (esquinas): %.1f° tubo (%.1f° tronz.), inglete [Frente curvo del peldaño]",
                fmtLen(m, R), Math.toDegrees(2.0 * half), tubF, 90.0 - tubF)
                : String.format(Locale.US,
                "Ext. A/B (esquinas): %.1f° tubo (%.1f° tronz.), inglete [Frente del peldaño]", tubF, 90.0 - tubF);
        double yMidF = yc - fl / 2.0;
        double xMidF = hb + (yMidF - yB) * dxS / dyS;
        double mx0 = hb + (fl / 2.0) * nx;
        double my0 = yB + (fl / 2.0) * ny;
        double axA = mx0 + ((yB - my0) / dyS) * dxS;
        double axB = mx0 + ((yMidF - my0) / dyS) * dxS;
        m.outerSegments.add(makeStraightPiece(m, lenSide, dSide, axA, yB, axB, yMidF, cRight));
        ProjectModel.CutPiece front = makeStraightPiece(m, lenFront, dFront, -xMidF, yMidF, xMidF, yMidF, cFront);
        if (curved) {
            // Pieza curva: tramos para la vista 3D y su numero sobre el arco.
            double rMid = R - fl / 2.0;
            front.slices = new ArrayList<>();
            for (int k = 0; k < arcK; k++) {
                front.slices.add(new double[][]{arcIn[k], arcIn[k + 1], arcOut[k + 1], arcOut[k]});
            }
            front.arcRadiusCm = rMid;
            front.arcSweepDeg = Math.toDegrees(2.0 * half);
            front.labelPt = new double[]{0.0, rMid, 0.0, 1.0};
        }
        m.outerSegments.add(front);
        m.outerSegments.add(makeStraightPiece(m, lenSide, dSide, -axA, yB, -axB, yMidF, cLeft));
        addFrameRow(m, 2, lenSide, dSide);
        addFrameRow(m, 1, lenFront, dFront);

        // Hueco que deja libre la pestaña vista desde arriba (entre los bordes interiores del marco).
        List<double[]> open = new ArrayList<>();
        open.add(new double[]{0.0, ySeam});
        if (curved) {
            for (int k = arcK; k >= 0; k--) open.add(arcIn[k]);
        } else {
            open.add(new double[]{xIn, yi});
            open.add(new double[]{-xIn, yi});
        }
        m.helOpenPoly = open.toArray(new double[0][]);

        // Interior (angulo de siempre): debajo de la pestaña del angulo (los barrotes llegan hasta el ala que cuelga).
        // Con solera de interior: la solera va por la cara interna de las pestañas (a ras con el angulo), asi que
        // llega solo hasta el borde interior de la pestaña (ancho del ala); con otros perfiles llega a la pared del ala colgante.
        // Angulo invertido: el interior llega hasta la cara interior de la pestaña vertical (la solera queda a ras de
        // la orilla de arriba de las pestañas; los demas perfiles se apoyan sobre la cara plana).
        // (En la escalera helicoidal no hay material alterno: solo cuenta si el relleno es solera.)
        boolean solFlush = m.infillSolera && !m.helAngleInverted;
        double dIn = solFlush ? fl : tl;
        double ytp = yc - dIn;
        // Orilla del interior: paralela al borde de afuera de cada lado, dIn hacia adentro (sigue la punta plana).
        double kx = dxS / dyS;
        double x0In = hb - dIn / dyS;
        double yp = yB + 0.5;
        if (x0In + 0.5 * kx < 0.05 && kx > 1e-6) yp = yB + (0.05 - x0In) / kx;
        yp = Math.min(yp, ytp - 1.0);
        double xbp = Math.max(0.05, x0In + (yp - yB) * kx);
        double xtp = Math.max(xbp + 0.1, x0In + (ytp - yB) * kx);
        List<double[]> v = new ArrayList<>();
        List<Boolean> cv = new ArrayList<>();
        v.add(new double[]{-xbp, yp});
        cv.add(false);
        v.add(new double[]{xbp, yp});
        cv.add(false);
        double topY = ytp;
        if (curved) {
            // Frente curvo: el interior termina en un arco de radio R - dIn (paralelo al frente).
            double rT = Math.max(1.0, R - dIn);
            double a0 = x0In - yB * kx;
            double qa = 1.0 + kx * kx;
            double qb = 2.0 * a0 * kx;
            double qc = a0 * a0 - rT * rT;
            double qd = qb * qb - 4.0 * qa * qc;
            double yt = (qd > 0.0) ? (-qb + Math.sqrt(qd)) / (2.0 * qa) : ytp;
            yt = Math.max(yp + 1.0, yt);
            double xt = Math.max(xbp + 0.1, x0In + (yt - yB) * kx);
            double aT = Math.atan2(xt, yt);
            double rr = Math.hypot(xt, yt);
            int st = 12;
            for (int k = 0; k <= st; k++) {
                double a = aT - 2.0 * aT * k / st;
                v.add(new double[]{rr * Math.sin(a), rr * Math.cos(a)});
                cv.add(k < st);
            }
            xtp = xt;
            topY = rr;
        } else {
            v.add(new double[]{xtp, ytp});
            cv.add(false);
            v.add(new double[]{-xtp, ytp});
            cv.add(false);
        }
        finishPoly(m, v, cv);
        m.innerWidthCm = 2.0 * xtp;
        m.innerHeightCm = topY - yp;

        // Postes de union (traslape entre escalones) y pasamanos.
        HelicalRail.Data rd = HelicalRail.compute(m);
        m.helRailData = rd;
        m.helTurnDeg = Math.toDegrees(rd.turnRad);

        String angDesc = m.helAngleInverted
                ? String.format(Locale.US, "Ángulo INVERTIDO: cara plana (%s) abajo y pestaña vertical hacia arriba", fmtLen(m, fl))
                : String.format(Locale.US, "Ángulo con la cara ancha (%s) hacia arriba", fmtLen(m, fl));
        m.cornerAngleSummary = String.format(Locale.US,
                "Escalera helicoidal | %d peldaños, cada uno gira %.1f° y sube %s | Diámetro desde arriba %s | %s | Frente del peldaño %s | Poste central: tubo 4\" ced. 40 de %s | Cortes: esquinas del frente %.1f° tubo (%.1f° tronz.), punta plana de %s contra el tubo: base %.1f° tubo (%.1f° tronz.) y unión al centro %.1f° tubo (%.1f° tronz.)",
                m.helSteps, m.helTurnDeg, fmtLen(m, rise), fmtLen(m, diam), angDesc, curved ? "curvo" : "recto",
                fmtLen(m, poleLen),
                tubF, 90.0 - tubF, fmtLen(m, 2.0 * hb), tubB, 90.0 - tubB, tubC, 90.0 - tubC);
        if (rd.linkOn) {
            m.cornerAngleSummary += String.format(Locale.US, " | Postes de unión: %d de %s%s", m.helSteps - 1,
                    fmtLen(m, rd.linkLen), rd.overlapRad > 1e-6
                            ? String.format(Locale.US, " (escalones traslapados %.1f°)", Math.toDegrees(rd.overlapRad)) : "");
        }
        if (rd.railOn) {
            m.cornerAngleSummary += String.format(Locale.US, " | Pasamanos a %s, %s",
                    fmtLen(m, rd.heightCm), HelicalRail.handShort(m, rd));
        }
    }

    /**
     * Escalera recta con zancas laterales: dibuja UN peldaño en planta (x = a lo largo del escalon, entre las zancas;
     * y = fondo, el frente hacia +y). Marco de angulo en los 4 lados (inglete a 45° en las esquinas) con la cara ancha
     * hacia arriba (o invertido), y el interior igual que en la helicoidal. Luego calcula la escalera completa.
     */
    private static void buildStraightStep(ProjectModel m) {
        double hgt = Math.max(16.0, m.stairHeightCm > 0.0 ? m.stairHeightCm : 300.0);
        m.stairHeightCm = hgt;
        m.helSteps = StraightStair.stepCount(hgt, m.helRiseCm);
        double rise = hgt / m.helSteps;
        m.helRiseCm = rise;
        m.stairAngleDeg = Math.max(StraightStair.ANGLE_MIN, Math.min(StraightStair.ANGLE_MAX, m.stairAngleDeg));
        m.stairWidthCm = Math.max(StraightStair.WIDTH_MIN, m.stairWidthCm);
        double b = Math.max(1.0, m.stringerSideBIn * INCH_TO_CM);
        // Zancas laterales: el peldaño va entre las dos zancas; en los demas acomodos va encima (todo el ancho).
        boolean sideStringers = m.shape.straightLayout() == 0;
        double stepLen = Math.max(20.0, sideStringers ? m.stairWidthCm - 2.0 * b : m.stairWidthCm);
        double depth = Math.max(StraightStair.TREAD_MIN, m.helTreadWideCm);
        m.helTreadWideCm = depth;

        double fl = Math.max(m.frameSideAIn, m.frameSideBIn) * INCH_TO_CM;
        double leg = Math.min(m.frameSideAIn, m.frameSideBIn) * INCH_TO_CM;
        double tl = gaugeMm(m.frameGauge, 3.0) / 10.0;
        fl = Math.min(fl, Math.min(stepLen, depth) / 2.0 - 1.0);
        m.helFlangeCm = fl;
        m.helLegCm = leg;
        m.helThickCm = tl;
        m.frameFaceCm = fl;
        m.frameDepthCm = leg;
        m.helStepAngleDeg = 0.0;
        m.helEndHalfCm = 0.0;

        double a = stepLen / 2.0;
        double e = depth / 2.0;
        // Marco: 4 piezas a inglete (vistas desde arriba: trapecios).
        double[][] cFront = {{-a, e}, {a, e}, {a - fl, e - fl}, {-a + fl, e - fl}};
        double[][] cBack = {{-a, -e}, {-a + fl, -e + fl}, {a - fl, -e + fl}, {a, -e}};
        double[][] cLeft = {{-a, -e}, {-a, e}, {-a + fl, e - fl}, {-a + fl, -e + fl}};
        double[][] cRight = {{a, -e}, {a - fl, -e + fl}, {a - fl, e - fl}, {a, e}};
        String dLong = "Ext. A/B (esquinas): 45.0° tubo (45.0° tronz.), inglete [Frente y parte de atrás del peldaño]";
        String dShort = sideStringers
                ? "Ext. A/B (esquinas): 45.0° tubo (45.0° tronz.), inglete [Lados del peldaño, contra las zancas]"
                : "Ext. A/B (esquinas): 45.0° tubo (45.0° tronz.), inglete [Lados del peldaño]";
        double ym = e - fl / 2.0;
        double xm = a - fl / 2.0;
        m.outerSegments.add(makeStraightPiece(m, stepLen, dLong, -a, ym, a, ym, cFront));
        m.outerSegments.add(makeStraightPiece(m, depth, dShort, xm, -e, xm, e, cRight));
        m.outerSegments.add(makeStraightPiece(m, stepLen, dLong, -a, -ym, a, -ym, cBack));
        m.outerSegments.add(makeStraightPiece(m, depth, dShort, -xm, -e, -xm, e, cLeft));
        addFrameRow(m, 2, stepLen, dLong);
        addFrameRow(m, 2, depth, dShort);

        // Hueco que deja libre la pestaña vista desde arriba.
        double ai = a - fl;
        double ei = e - fl;
        m.helOpenPoly = new double[][]{{-ai, -ei}, {ai, -ei}, {ai, ei}, {-ai, ei}};

        // Interior: como en la helicoidal (debajo de la pestaña hasta el ala que cuelga; solera a ras de la pestaña).
        boolean solFlush = m.infillSolera && !m.helAngleInverted;
        double dIn = solFlush ? fl : tl;
        double xi = Math.max(1.0, a - dIn);
        double yi = Math.max(1.0, e - dIn);
        List<double[]> v = new ArrayList<>();
        List<Boolean> cv = new ArrayList<>();
        v.add(new double[]{-xi, -yi});
        cv.add(false);
        v.add(new double[]{xi, -yi});
        cv.add(false);
        v.add(new double[]{xi, yi});
        cv.add(false);
        v.add(new double[]{-xi, yi});
        cv.add(false);
        finishPoly(m, v, cv);
        m.innerWidthCm = 2.0 * xi;
        m.innerHeightCm = 2.0 * yi;

        m.helRailData = null;
        m.helTurnDeg = 0.0;
        StraightStair.Data d = StraightStair.compute(m, stepLen, depth, leg);
        m.straightData = d;
        String angDesc = m.helAngleInverted
                ? String.format(Locale.US, "Ángulo INVERTIDO: cara plana (%s) abajo y pestaña vertical hacia arriba", fmtLen(m, fl))
                : String.format(Locale.US, "Ángulo con la cara ancha (%s) hacia arriba", fmtLen(m, fl));
        m.cornerAngleSummary = StraightStair.summary(m, d) + " | " + angDesc
                + " | Cortes del marco del peldaño: esquinas a 45° tubo (45° tronz.), inglete";
    }

    /** Escalera recta: multiplica las piezas de un peldaño por la cantidad de peldaños y agrega las zancas. */
    private static void finishStraight(ProjectModel m) {
        // Peldaños de angulo (con dos tramos, el descanso va en lugar de uno de ellos).
        int n = Math.max(1, m.straightData != null && m.straightData.treads > 0 ? m.straightData.treads : m.helSteps);
        for (ProjectModel.CutPiece cp : m.cutList) cp.quantity *= n;
        StraightStair.addCutRows(m, m.straightData);
    }

    /**
     * Escalera helicoidal (angulo de siempre, cara ancha arriba): quita los tramos del interior tapados a lo ancho en
     * mas de la mitad (su eje queda debajo de la pestaña) en todo su largo. (Los barrotes tapados en mas de la mitad ya no se generan: ver hiddenBars; asi
     * los tramos que llegan al marco nunca se quitan y nada queda despegado.)
     */
    private static void removeHiddenUnderFlange(ProjectModel m) {
        double[][] open = m.helOpenPoly;
        if (open == null || open.length < 3) return;
        for (int i = m.innerSegments.size() - 1; i >= 0; i--) {
            ProjectModel.CutPiece p = m.innerSegments.get(i);
            if (centerSeenLen(p, open) >= 0.5) continue;
            m.innerSegments.remove(i);
            for (int k = m.cutList.size() - 1; k >= 0; k--) {
                ProjectModel.CutPiece r = m.cutList.get(k);
                if ("Interior".equals(r.group) && r.alt == p.alt && r.quantity > 0
                        && Math.abs(r.lengthCm - p.lengthCm) < 0.06
                        && (r.cutAngles == null ? p.cutAngles == null : r.cutAngles.equals(p.cutAngles))) {
                    r.quantity--;
                    if (r.quantity <= 0) m.cutList.remove(k);
                    break;
                }
            }
        }
    }

    /**
     * Largo (cm) del eje de la pieza que queda en el hueco, es decir, donde la pestaña tapa MENOS de la mitad de su
     * cara vista desde arriba.
     */
    private static double centerSeenLen(ProjectModel.CutPiece p, double[][] open) {
        double dx = p.x2 - p.x1;
        double dy = p.y2 - p.y1;
        double len = Math.hypot(dx, dy);
        if (len < 1e-6) return 0.0;
        int steps = Math.max(8, (int) Math.ceil(len / 0.25));
        int seen = 0;
        for (int k = 0; k <= steps; k++) {
            double t = (double) k / steps;
            double px = p.x1 + dx * t;
            double py = p.y1 + dy * t;
            if (insideOpen(open, px, py) && edgeDist(open, px, py) > 0.05) seen++;
        }
        return len * seen / (steps + 1.0);
    }

    /**
     * Que parte de la pieza (0 a 1) se ve desde arriba: se revisan puntos de su eje y de sus dos cantos; cuenta el
     * que cae dentro del hueco a mas de 2 mm del borde.
     */
    private static double pieceSeenFraction(ProjectModel.CutPiece p, double half, double[][] open) {
        double dx = p.x2 - p.x1;
        double dy = p.y2 - p.y1;
        double len = Math.hypot(dx, dy);
        if (len < 1e-6) return 1.0;
        double nx = -dy / len;
        double ny = dx / len;
        int steps = Math.max(8, (int) Math.ceil(len / 0.5));
        int seen = 0;
        int total = 0;
        for (int k = 0; k <= steps; k++) {
            double t = (double) k / steps;
            double bx = p.x1 + dx * t;
            double by = p.y1 + dy * t;
            for (int w = -1; w <= 1; w++) {
                double px = bx + nx * half * w;
                double py = by + ny * half * w;
                total++;
                if (insideOpen(open, px, py) && edgeDist(open, px, py) > 0.2) seen++;
            }
        }
        return total == 0 ? 1.0 : (double) seen / total;
    }

    private static boolean insideOpen(double[][] poly, double x, double y) {
        boolean in = false;
        for (int i = 0, j = poly.length - 1; i < poly.length; j = i++) {
            double xi = poly[i][0], yi = poly[i][1], xj = poly[j][0], yj = poly[j][1];
            if (((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / (yj - yi) + xi)) in = !in;
        }
        return in;
    }

    private static double edgeDist(double[][] poly, double x, double y) {
        double best = Double.MAX_VALUE;
        for (int i = 0, j = poly.length - 1; i < poly.length; j = i++) {
            best = Math.min(best, distPointSeg(x, y, poly[j], poly[i]));
        }
        return best;
    }

    /** Multiplica las piezas de un peldaño por la cantidad de peldaños y agrega el poste central y su placa. */
    private static void finishHelical(ProjectModel m) {
        int n = Math.max(1, m.helSteps);
        for (ProjectModel.CutPiece cp : m.cutList) cp.quantity *= n;
        double len = m.helPoleLenCm;
        String dPole = String.format(Locale.US,
                "Tubo Ø4\" cédula 40 (Ø ext. 4.500\", pared 6.02 mm): largo %s | Corte recto 90° en ambos extremos | Soldar sobre su placa y recibir los peldaños",
                fmtLen(m, len));
        ProjectModel.CutPiece pole = new ProjectModel.CutPiece("Poste central", "Tubo Red. Ced. 4\"", 1, len, dPole, 0, 0, 0, 0);
        pole.number = 1;
        pole.label = "T1";
        m.cutList.add(pole);
        double side = HEL_POLE_OD_CM + 2.0 * HEL_PLATE_OVERHANG_CM;
        String dPlate = String.format(Locale.US,
                "Placa de acero %s: %s x %s | Sobresale 4\" (10.16 cm) a cada lado del tubo | Corte recto, soldar al pie del poste",
                plateThickLabel(m), fmtLen(m, side), fmtLen(m, side));
        ProjectModel.CutPiece plate = new ProjectModel.CutPiece("Placa", "Placa acero " + plateThickName(m), 1, side, dPlate, 0, 0, 0, 0);
        plate.number = 1;
        plate.label = "P1";
        m.cutList.add(plate);
        // Postes de union entre escalones y pasamanos (ya vienen con su cantidad total).
        HelicalRail.addCutRows(m, m.helRailData);
    }

    private static ProjectModel.CutPiece newInterior(ProjectModel m, boolean alt, double len, String desc,
                                                     double x1, double y1, double x2, double y2) {
        ProjectModel.CutPiece p = new ProjectModel.CutPiece("Interior",
                alt ? m.altProfileName : m.infillProfileName, 1, len, desc, x1, y1, x2, y2);
        p.alt = alt;
        return p;
    }

    private static void addListRow(ProjectModel m, boolean alt, int qty, double len, String desc) {
        if (qty <= 0) return;
        ProjectModel.CutPiece r = new ProjectModel.CutPiece("Interior",
                alt ? m.altProfileName : m.infillProfileName, qty, len, desc, 0, 0, 0, 0);
        r.alt = alt;
        m.cutList.add(r);
    }

    /** Filas de la lista de cortes para barras iguales en largo: una fila por material. */
    private static void addListRows(ProjectModel m, boolean[] alt, double len, String desc) {
        addListRows(m, alt, null, len, desc);
    }

    /** Igual, sin contar las posiciones marcadas en 'skip' (las que van en tramos cortos). */
    private static void addListRows(ProjectModel m, boolean[] alt, boolean[] skip, double len, String desc) {
        int nAlt = 0;
        int nNorm = 0;
        for (int i = 0; i < alt.length; i++) {
            if (skip != null && i < skip.length && skip[i]) continue;
            if (alt[i]) nAlt++;
            else nNorm++;
        }
        addListRow(m, false, nNorm, len, desc);
        addListRow(m, true, nAlt, len, desc);
    }

    /**
     * Plantillas intercaladas (todas las piezas del mismo material): true = en esa posicion van dos tramos cortos, uno
     * en cada punta (en vertical: uno arriba y uno abajo), en lugar de la pieza entera.
     * Plantilla 1: largo, corto, largo, corto... Plantilla 2: largo, corto, corto, largo, corto, corto, largo...
     */
    private static boolean[] shortPlan(ProjectModel m, int n) {
        boolean[] r = new boolean[Math.max(0, n)];
        if (m.shape.isStepStair()) return r; // en el peldaño de escalera no hay plantillas intercaladas
        for (int i = 0; i < r.length; i++) {
            if (m.altTemplate == 1) r[i] = (i % 2 == 1);
            else if (m.altTemplate == 2) r[i] = (i % 3 != 0);
        }
        return r;
    }

    /**
     * Posicion corta de la plantilla intercalada: un tramo corto desde cada punta (contra el marco, con su corte) y la
     * punta libre a escuadra. Si los dos tramos casi se tocan (menos de 2 cm de hueco) no se parte y regresa false
     * (va la pieza entera). Con 'against' los tramos tambien se parten contra las piezas enteras del otro sentido.
     */
    private static boolean addShortPair(ProjectModel m, double x1, double y1, double x2, double y2,
                                        double angA, double angB, double pieceW, String tag, boolean alt,
                                        List<ProjectModel.CutPiece> against, double halfBar) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        double s = Math.max(1.0, m.altShortLenCm);
        if (len < 1.0 || 2.0 * s > len - 2.0) return false;
        double ux = dx / len;
        double uy = dy / len;
        double ax = x1 + ux * s;
        double ay = y1 + uy * s;
        double bx = x2 - ux * s;
        double by = y2 - uy * s;
        String t = tag + " corto";
        if (against != null) {
            addSplitPiecesAB(m, x1, y1, ax, ay, against, halfBar, angA, 90.0, t, alt);
            addSplitPiecesAB(m, bx, by, x2, y2, against, halfBar, 90.0, angB, t, alt);
            return true;
        }
        double tipA = (angA < 89.0) ? (pieceW / 2.0) / Math.tan(Math.toRadians(angA)) : 0.0;
        double tipB = (angB < 89.0) ? (pieceW / 2.0) / Math.tan(Math.toRadians(angB)) : 0.0;
        double lenA = s + Math.max(0.0, tipA);
        double lenB = s + Math.max(0.0, tipB);
        String dA = shortDesc(angA, t);
        String dB = shortDesc(angB, t);
        m.innerSegments.add(newInterior(m, alt, lenA, dA, x1, y1, ax, ay));
        m.innerSegments.add(newInterior(m, alt, lenB, dB, bx, by, x2, y2));
        if (dA.equals(dB) && Math.abs(lenA - lenB) < 0.05) {
            addListRow(m, alt, 2, lenA, dA);
        } else {
            addListRow(m, alt, 1, lenA, dA);
            addListRow(m, alt, 1, lenB, dB);
        }
        return true;
    }

    private static String shortDesc(double frameAng, String tag) {
        return String.format(Locale.US, "Marco: %s° tubo (%s° tronz.) | Punta libre: 90° tubo (0° tronz.) [%s]",
                angTxt(frameAng), angTxt(Math.abs(90.0 - frameAng)), tag);
    }

    /**
     * Alternancia desde el centro: la pieza central es del material 'centerAlt' y cada paso hacia
     * afuera cambia de material (con 3: S-R-S, con 5: R-S-R-S-R, ...). true = material alterno.
     */
    private static boolean[] alternation(int n, boolean centerAlt) {
        boolean[] r = new boolean[Math.max(0, n)];
        if (n <= 0) return r;
        if (n % 2 == 1) {
            int c = (n - 1) / 2;
            for (int i = 0; i < n; i++) {
                int k = Math.abs(i - c);
                r[i] = (k % 2 == 0) ? centerAlt : !centerAlt;
            }
        } else {
            for (int i = 0; i < n; i++) r[i] = (i % 2 == 0) ? centerAlt : !centerAlt;
        }
        return r;
    }

    /**
     * Material de cada barra de una direccion (true = material alterno). Las plantillas intercaladas ya no mezclan
     * materiales (son tramos cortos y largos del mismo material, ver shortPlan): todas van del material del interior.
     */
    private static boolean[] templatePlan(ProjectModel m, int n) {
        return new boolean[Math.max(0, n)];
    }

    private static double[] widthsOf(ProjectModel m, boolean[] alt) {
        double[] w = new double[alt.length];
        for (int i = 0; i < alt.length; i++) w[i] = alt[i] ? m.altFaceCm : m.infillFaceCm;
        return w;
    }

    private static boolean anyAlt(boolean[] alt) {
        for (boolean b : alt) if (b) return true;
        return false;
    }

    private static double sum(double[] v) {
        double t = 0.0;
        for (double x : v) t += x;
        return t;
    }

    /** Ancho de barra para calcular cuantas caben (las plantillas intercaladas usan el mismo material). */
    private static double fitWidth(ProjectModel m, double barW) {
        return barW;
    }

    /**
     * Centros (desde el inicio del tramo) de barras de distinto ancho con la MISMA luz libre entre piezas
     * y contra los bordes: luz = (tramo - suma de anchos) / (n + 1). out[0] = luz.
     */
    private static double[] uniformCenters(double start, double span, double[] w, double[] gapOut) {
        int n = w.length;
        boolean equal = true;
        for (int i = 1; i < n; i++) if (w[i] != w[0]) equal = false;
        double[] c = new double[n];
        if (equal && n > 0) {
            // Mismo ancho en todas: misma formula de siempre (resultado identico al de antes).
            double gap = (span - n * w[0]) / (n + 1);
            gapOut[0] = gap;
            for (int i = 1; i <= n; i++) c[i - 1] = start + i * gap + (i - 0.5) * w[0];
            return c;
        }
        double gap = (span - sum(w)) / (n + 1);
        gapOut[0] = gap;
        double acc = 0.0;
        for (int i = 0; i < n; i++) {
            c[i] = start + gap * (i + 1) + acc + w[i] / 2.0;
            acc += w[i];
        }
        return c;
    }

    static void appendCustomStrokes(ProjectModel m, double inW, double inH) {
        if (m.customStrokes.isEmpty()) return;
        double hw = inW / 2.0;
        double hh = inH / 2.0;
        double kerfCm = Math.max(0.0, m.kerfMm / 10.0);
        double minGap = Math.max(MIN_CLEAR_GAP_CM, kerfCm);

        // Marcos poligonales (hexagono, octagono, circulo): el area util es el poligono, no su cuadro envolvente.
        curPoly = innerPolygonOf(m);
        curCircleR = (m.shape == ProjectModel.ShapeType.CIRCLE && curPoly != null)
                ? Math.hypot(curPoly[0][0], curPoly[0][1]) * Math.cos(Math.PI / m.shape.sides) : 0.0;
        curPolyCurved = (m.shape.isCustomPoly() && curPoly != null) ? m.shapeInnerCurved : null;
        List<double[]> frameWalls = new ArrayList<>();
        frameWalls.add(new double[]{-hw, -hh, hw, -hh});
        frameWalls.add(new double[]{hw, -hh, hw, hh});
        frameWalls.add(new double[]{hw, hh, -hw, hh});
        frameWalls.add(new double[]{-hw, hh, -hw, -hh});
        if (curPoly != null) {
            for (int pi = 0; pi < curPoly.length; pi++) {
                double[] a = curPoly[pi];
                double[] b = curPoly[(pi + 1) % curPoly.length];
                frameWalls.add(new double[]{a[0], a[1], b[0], b[1]});
            }
        }

        List<ProjectModel.CutPiece> frozenWalls = new ArrayList<>(m.innerSegments);
        int totalPiecesAdded = 0;
        double sumUniformGaps = 0.0;
        int gapSamples = 0;
        int activeIdxForGap = (m.activeStrokeIndex >= 0 && m.activeStrokeIndex < m.customStrokes.size())
                ? m.activeStrokeIndex : m.customStrokes.size() - 1;
        double activeGap = -1.0;
        int activePlaced = 0;
        int activeMaxCopies = 40;

        for (int idx = 0; idx < m.customStrokes.size(); idx++) {
            ProjectModel.CustomStroke stroke = m.customStrokes.get(idx);
            if (stroke.pointsCm.size() < 2) continue;

            double[] p0 = stroke.pointsCm.get(0);
            double[] p1 = stroke.pointsCm.get(stroke.pointsCm.size() - 1);

            double dx = p1[0] - p0[0];
            double dy = p1[1] - p0[1];
            if (Math.hypot(dx, dy) < 0.5) continue;

            // Material propio del grupo (se congela al dibujarlo; lo ya dibujado no cambia si luego se elige otro).
            ProjectModel.MatSpec sp = stroke.spec != null ? stroke.spec : m.infillSpec();
            ProjectModel.MatSpec spAlt = stroke.altSpec != null ? stroke.altSpec : m.altSpec();
            if (stroke.solera) {
                appendSolera(m, idx, stroke, sp, hw, hh, frameWalls);
                continue;
            }
            double barW = Math.max(0.5, sp.faceCm);
            double halfBar = barW / 2.0;
            double effHalfBar = halfBar + kerfCm * 0.5;
            int attachSide = 0;

            double[] clippedStroke = clipSegmentToBox(p0[0], p0[1], p1[0], p1[1],
                    -hw + 0.1, hw - 0.1, -hh + 0.1, hh - 0.1);
            double rawMidX = (clippedStroke != null) ? 0.5 * (clippedStroke[0] + clippedStroke[2]) : 0.5 * (p0[0] + p1[0]);
            double rawMidY = (clippedStroke != null) ? 0.5 * (clippedStroke[1] + clippedStroke[3]) : 0.5 * (p0[1] + p1[1]);

            double drawnDeg = Math.toDegrees(Math.atan2(dy, dx));
            double snappedDeg = snapToNearest45(drawnDeg);
            boolean isStraight = (Math.abs(snappedDeg % 90.0) < 1.0);

            // Poste de anclaje (solo barandal de escalera): siempre vertical, sin importar el trazo ni la inclinacion del pincel.
            final boolean isAnchor = (stroke.postMode == 3) && m.shape.isStair();
            double finalDeg = isAnchor ? 90.0 : (snappedDeg + stroke.angleOffsetDeg + m.brushTiltAdjustDeg);
            double rad = Math.toRadians(finalDeg);

            double ux = Math.cos(rad);
            double uy = Math.sin(rad);
            double nx = -uy;
            double ny = ux;

            List<double[]> baseWalls = new ArrayList<>();
            baseWalls.add(new double[]{-hw, -hh, hw, -hh});
            baseWalls.add(new double[]{hw, -hh, hw, hh});
            baseWalls.add(new double[]{hw, hh, -hw, hh});
            baseWalls.add(new double[]{-hw, hh, -hw, -hh});
            if (curPoly != null) {
                for (int pi = 4; pi < frameWalls.size(); pi++) baseWalls.add(frameWalls.get(pi));
            }
            for (ProjectModel.CutPiece w : frozenWalls) {
                baseWalls.add(new double[]{w.x1, w.y1, w.x2, w.y2, m.faceOf(w) * 0.5});
            }

            double[] seedPt = findSeedInOpenSpace(rawMidX, rawMidY, hw, hh, baseWalls, effHalfBar);
            double sMidX = seedPt[0];
            double sMidY = seedPt[1];

            CellRegion cell = buildConnectedCellRegion(sMidX, sMidY, hw, hh, baseWalls, effHalfBar);
            double[] spanBounds = exactEdgeSpan(cell, nx, ny, hw, hh, baseWalls, effHalfBar);
            double minSpanProj = spanBounds[0];
            double maxSpanProj = spanBounds[1];
            double rawClearSpan = Math.max(0.0, maxSpanProj - minSpanProj);

            // Pincel intercalado: se cuenta con el ancho del material mas grueso de los dos.
            double stripW = stroke.altMaterial ? Math.max(barW, spAlt.faceCm) : barW;
            int maxByClear = Math.max(1, (int) Math.floor((rawClearSpan - minGap) / (stripW + minGap)));
            maxByClear = Math.min(40, maxByClear);
            if (stroke.altMaterial && maxByClear % 2 == 0) maxByClear = Math.max(1, maxByClear - 1);
            if (idx == m.activeStrokeIndex || (m.activeStrokeIndex < 0 && idx == m.customStrokes.size() - 1)) {
                activeMaxCopies = maxByClear;
            }

            int requestedCopies = Math.max(1, stroke.copies);
            int allowedCopies = Math.max(1, Math.min(Math.min(40, requestedCopies), maxByClear));
            if (stroke.altMaterial && allowedCopies % 2 == 0) allowedCopies = Math.max(1, allowedCopies - 1);

            // Material de cada poste del grupo: normal, o alternado desde el centro (pincel intercalado).
            boolean[] altOf = stroke.altMaterial ? alternation(allowedCopies, false) : new boolean[allowedCopies];
            double[] widthOf = new double[altOf.length];
            for (int wi = 0; wi < altOf.length; wi++) widthOf[wi] = altOf[wi] ? spAlt.faceCm : sp.faceCm;
            double[] prefixW = new double[allowedCopies + 1];
            for (int k = 0; k < allowedCopies; k++) prefixW[k + 1] = prefixW[k] + widthOf[k];

            double totalClearForCopies = Math.max(0.0, rawClearSpan - prefixW[allowedCopies]);
            double uniformGap = totalClearForCopies / (allowedCopies + 1.0);

            boolean shortGroup = (stroke.postMode == 1 || stroke.postMode == 2);
            double wantShort = Math.max(1.0, stroke.shortLenCm > 0.0 ? stroke.shortLenCm : 1.0);

            String modeLabel = isAnchor ? "Anclaje" : (isStraight ? "Recta" : "Diagonal");
            List<ProjectModel.CutPiece> strokeGenerated = new ArrayList<>();
            List<double[]> localWalls = new ArrayList<>(baseWalls);
            int placedInStroke = 0;

            for (int c = 1; c <= allowedCopies; c++) {
                if (stroke.skippedIndices.contains(c)) continue;

                boolean pieceAlt = altOf[c - 1];
                double pieceW = widthOf[c - 1];
                double pieceHalf = pieceW / 2.0;
                double pieceEffHalf = pieceHalf + kerfCm * 0.5;

                double targetProj = (allowedCopies == 1)
                        ? ((minSpanProj + maxSpanProj) * 0.5)
                        : (minSpanProj + uniformGap * c + prefixW[c - 1] + pieceHalf);

                double[] anchor = cell.findBestAnchorAtProj(targetProj, ux, uy, nx, ny, localWalls, pieceEffHalf);
                if (anchor == null) continue;

                double anchorX = anchor[0];
                double anchorY = anchor[1];

                // Postes cortos: se centran donde se dibujo el trazo (si ese punto esta libre).
                boolean shortPost = shortGroup && (stroke.postMode == 1 || (c % 2 == 0));

                double maxRay = Math.hypot(inW, inH) * 2.0;
                double[] leftRay = trimRayAgainstWalls(anchorX - nx * pieceEffHalf, anchorY - ny * pieceEffHalf, ux, uy, maxRay, localWalls);
                double[] centerRay = trimRayAgainstWalls(anchorX, anchorY, ux, uy, maxRay, localWalls);
                double[] rightRay = trimRayAgainstWalls(anchorX + nx * pieceEffHalf, anchorY + ny * pieceEffHalf, ux, uy, maxRay, localWalls);

                double posT = Math.min(leftRay[0], Math.min(centerRay[0], rightRay[0]));
                double negT = Math.min(leftRay[1], Math.min(centerRay[1], rightRay[1]));
                double wallAnglePosDeg = centerRay[2];
                double wallAngleNegDeg = centerRay[3];

                // El poste nunca sale del espacio (celda conectada) donde se creo el grupo.
                double[] lim = cell.limitAlong(anchorX, anchorY, ux, uy, posT, negT);
                posT = lim[0];
                negT = lim[1];
                // Marco circular: los barrotes llegan al aro con corte recto.
                if (curCircleR > 0.0) {
                    if (Math.hypot(anchorX + ux * posT, anchorY + uy * posT) >= curCircleR - 3.0) wallAnglePosDeg = 90.0;
                    if (Math.hypot(anchorX - ux * negT, anchorY - uy * negT) >= curCircleR - 3.0) wallAngleNegDeg = 90.0;
                }

                if (posT + negT < Math.max(pieceW * 0.5, 1.0)) continue;

                if (isAnchor) {
                    // Poste de anclaje: baja hasta el borde exterior del larguero de abajo y termina con corte recto (apoya en su placa).
                    negT += Math.max(0.0, m.railVertThickCm) + Math.max(0.0, m.anchorDropCm);
                    wallAngleNegDeg = 90.0;
                }
                // Marco con arco / esquinas redondeadas: donde el poste llega a la curva, corte recto.
                if (curPolyCurved != null) {
                    if (endOnCurve(anchorX + ux * posT, anchorY + uy * posT)) wallAnglePosDeg = 90.0;
                    if (endOnCurve(anchorX - ux * negT, anchorY - uy * negT)) wallAngleNegDeg = 90.0;
                }

                if (shortPost) {
                    // Poste corto: siempre queda PEGADO al marco o a un poste (el que esta mas cerca de donde
                    // se empezo a dibujar con el dedo); el otro extremo queda libre con corte recto de 90 grados.
                    double total = posT + negT;
                    double len = Math.min(wantShort, total);
                    if (attachSide == 0) {
                        double hpx = anchorX + ux * posT, hpy = anchorY + uy * posT;
                        double hnx = anchorX - ux * negT, hny = anchorY - uy * negT;
                        attachSide = (Math.hypot(hpx - p0[0], hpy - p0[1]) <= Math.hypot(hnx - p0[0], hny - p0[1])) ? 1 : -1;
                    }
                    if (len < total - 1e-6) {
                        if (attachSide > 0) {
                            anchorX += ux * (posT - len);
                            anchorY += uy * (posT - len);
                            wallAngleNegDeg = 90.0;
                        } else {
                            anchorX -= ux * negT;
                            anchorY -= uy * negT;
                            wallAnglePosDeg = 90.0;
                        }
                        posT = len;
                        negT = 0.0;
                    }
                }

                double[] clipped = isAnchor
                        ? new double[]{anchorX - ux * negT, anchorY - uy * negT, anchorX + ux * posT, anchorY + uy * posT}
                        : clipSegmentToBox(
                        anchorX - ux * negT, anchorY - uy * negT,
                        anchorX + ux * posT, anchorY + uy * posT,
                        -hw, hw, -hh, hh
                );
                if (clipped == null) continue;

                double sx = clipped[0], sy = clipped[1], ex = clipped[2], ey = clipped[3];
                double centerLen = Math.hypot(ex - sx, ey - sy);
                if (centerLen < 0.8) continue;

                double tipExtraA = (wallAngleNegDeg < 89.0) ? (pieceHalf / Math.tan(Math.toRadians(wallAngleNegDeg))) : 0.0;
                double tipExtraB = (wallAnglePosDeg < 89.0) ? (pieceHalf / Math.tan(Math.toRadians(wallAnglePosDeg))) : 0.0;
                double realCutLen = centerLen + Math.max(0.0, tipExtraA) + Math.max(0.0, tipExtraB);

                String pieceDesc = String.format(Locale.US,
                        "Ext. A: %.1f deg tubo (%.1f deg tronz.) | Ext. B: %.1f deg tubo (%.1f deg tronz.) [%s #%d]",
                        wallAngleNegDeg, Math.abs(90.0 - wallAngleNegDeg),
                        wallAnglePosDeg, Math.abs(90.0 - wallAnglePosDeg),
                        shortPost ? (modeLabel + " corta") : modeLabel, idx + 1);

                ProjectModel.CutPiece piece = addPieceSpec(m, idx, c, realCutLen, pieceDesc, sx, sy, ex, ey, pieceAlt,
                        pieceAlt ? spAlt : sp, shortPost, false);
                strokeGenerated.add(piece);
                if (isAnchor) {
                    piece.anchorPost = true;
                    addAnchorPlate(m, piece, pieceAlt ? spAlt : sp);
                }
                localWalls.add(new double[]{sx, sy, ex, ey, pieceHalf});
                totalPiecesAdded++;
                placedInStroke++;
            }

            if (placedInStroke > 0) {
                sumUniformGaps += uniformGap;
                gapSamples++;
                if (idx == activeIdxForGap) {
                    activeGap = uniformGap;
                    activePlaced = placedInStroke;
                }
            }
            frozenWalls.addAll(strokeGenerated);
        }

        m.maxAllowedCopiesForActiveStroke = activeMaxCopies;
        curPoly = null;
        curCircleR = 0.0;
        curPolyCurved = null;
        // Las soleras van DETRAS de los postes: se dibujan primero.
        List<ProjectModel.CutPiece> soleras = new ArrayList<>();
        for (ProjectModel.CutPiece sp0 : m.innerSegments) {
            if (sp0.solera) soleras.add(sp0);
        }
        if (!soleras.isEmpty()) {
            m.innerSegments.removeAll(soleras);
            m.innerSegments.addAll(0, soleras);
        }
        if (totalPiecesAdded > 0 && gapSamples > 0) {
            double avgGap = sumUniformGaps / gapSamples;
            // La luz que se muestra es la del grupo/espacio activo, no el promedio de todos
            double shownGap = (activeGap >= 0.0) ? activeGap : avgGap;
            m.clearSpacingCm = shownGap;
            avgGap = shownGap;
            int activeIdx = activeIdxForGap;
            ProjectModel.CustomStroke act = m.customStrokes.get(activeIdx);
            m.spacingAdvisory = String.format(Locale.US,
                    "Grupo #%d: %d pz | Angulo %+.0f deg | Luz libre uniforme: %s (%d pz activas).",
                    activeIdx + 1, act.copies, act.angleOffsetDeg,
                    LocalizationHelper.formatShortLength(Math.max(0.0, avgGap), m.unitSystem),
                    totalPiecesAdded);
        }
    }

    // ------------------------------------------------------------------
    // Marco con arco de medio punto, con esquinas redondeadas y pasamanos inclinado de escalera
    // ------------------------------------------------------------------

    /** Por arista del poligono interior (pincel): true = tramo curvo (arco / esquina redondeada). */
    private static boolean[] curPolyCurved = null;

    private static double distPointSeg(double px, double py, double[] a, double[] b) {
        double dx = b[0] - a[0];
        double dy = b[1] - a[1];
        double l2 = dx * dx + dy * dy;
        double t = l2 < 1e-12 ? 0.0 : Math.max(0.0, Math.min(1.0, ((px - a[0]) * dx + (py - a[1]) * dy) / l2));
        return Math.hypot(px - (a[0] + t * dx), py - (a[1] + t * dy));
    }

    /** true si el punto esta (a menos de 3 cm) sobre un tramo CURVO del marco interior. */
    private static boolean endOnCurve(double x, double y) {
        if (curPoly == null || curPolyCurved == null) return false;
        int n = curPoly.length;
        double best = Double.MAX_VALUE;
        boolean curved = false;
        for (int i = 0; i < n && i < curPolyCurved.length; i++) {
            double d = distPointSeg(x, y, curPoly[i], curPoly[(i + 1) % n]);
            if (d < best) {
                best = d;
                curved = curPolyCurved[i];
            }
        }
        return curved && best <= 3.0;
    }

    /** Angulo (0 a 90) entre una barra y la pared donde termina; 90 (corte recto) si termina en una curva. */
    private static double endAngleAt(double[][] poly, boolean[] curved, double px, double py, double ux, double uy) {
        int n = poly.length;
        double best = Double.MAX_VALUE;
        int bi = -1;
        for (int i = 0; i < n; i++) {
            double d = distPointSeg(px, py, poly[i], poly[(i + 1) % n]);
            if (d < best) {
                best = d;
                bi = i;
            }
        }
        if (bi < 0) return 90.0;
        if (curved != null && bi < curved.length && curved[bi]) return 90.0;
        double[] a = poly[bi];
        double[] b = poly[(bi + 1) % n];
        double ex = b[0] - a[0];
        double ey = b[1] - a[1];
        double el = Math.hypot(ex, ey);
        if (el < 1e-9) return 90.0;
        double ang = Math.toDegrees(Math.acos(clamp(Math.abs(ux * ex / el + uy * ey / el), 0.0, 1.0)));
        return ang < 1.5 ? 90.0 : ang;
    }

    /** Distancia desde el centro (0,0) hasta el borde del poligono en la direccion (ux, uy). */
    private static double rayHitDistance(double[][] poly, double ux, double uy) {
        double best = 0.0;
        int n = poly.length;
        for (int i = 0; i < n; i++) {
            double[] a = poly[i];
            double[] b = poly[(i + 1) % n];
            double ex = b[0] - a[0];
            double ey = b[1] - a[1];
            double d = ex * uy - ux * ey;
            if (Math.abs(d) < 1e-12) continue;
            double t = (ex * a[1] - ey * a[0]) / d;
            double s = (ux * a[1] - uy * a[0]) / d;
            if (t > 1e-6 && s >= -1e-9 && s <= 1.0 + 1e-9) best = Math.max(best, t);
        }
        return best;
    }

    private static double[] pol(double cx, double cy, double r, double deg) {
        double a = Math.toRadians(deg);
        return new double[]{cx + r * Math.cos(a), cy + r * Math.sin(a)};
    }

    private static String fmtLen(ProjectModel m, double cm) {
        return LocalizationHelper.formatShortLength(cm, m.unitSystem);
    }

    private static String arcDesc(ProjectModel m, double sweep, double rc) {
        return String.format(Locale.US,
                "Arco %.0f° curvado (rolar) | Radio de rolado (eje) %s | Corte recto 90° en cada punta, soldar a tope",
                sweep, fmtLen(m, rc));
    }

    /** Pieza curva del marco (tubo rolado) entre los angulos a0 y a1 (grados, a1 > a0) con centro (cx, cy). */
    private static ProjectModel.CutPiece makeArcPiece(ProjectModel m, double cx, double cy, double rOut, double rIn,
                                                      double a0, double a1, String desc, double[] labelDir) {
        double rc = (rOut + rIn) / 2.0;
        double sweep = a1 - a0;
        int steps = Math.max(4, (int) Math.ceil(sweep / 7.5));
        double[][] outer = new double[steps + 1][];
        double[][] inner = new double[steps + 1][];
        double[][] center = new double[steps + 1][];
        for (int i = 0; i <= steps; i++) {
            double a = a0 + sweep * i / steps;
            outer[i] = pol(cx, cy, rOut, a);
            inner[i] = pol(cx, cy, rIn, a);
            center[i] = pol(cx, cy, rc, a);
        }
        double[][] contour = new double[2 * (steps + 1)][];
        for (int i = 0; i <= steps; i++) {
            contour[i] = outer[i];
            contour[steps + 1 + i] = inner[steps - i];
        }
        double len = Math.toRadians(sweep) * rc;
        ProjectModel.CutPiece p = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, len, desc,
                center[0][0], center[0][1], center[steps][0], center[steps][1]);
        p.contour2D = contour;
        p.centerline = center;
        p.arcRadiusCm = rc;
        p.arcSweepDeg = sweep;
        p.slices = new ArrayList<>();
        for (int i = 0; i < steps; i++) {
            p.slices.add(new double[][]{outer[i], outer[i + 1], inner[i + 1], inner[i]});
        }
        double[] mid = pol(cx, cy, rc, a0 + sweep / 2.0);
        p.labelPt = new double[]{mid[0], mid[1], labelDir[0], labelDir[1]};
        return p;
    }

    private static ProjectModel.CutPiece makeStraightPiece(ProjectModel m, double len, String desc,
                                                           double x1, double y1, double x2, double y2,
                                                           double[][] contour) {
        ProjectModel.CutPiece p = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, len, desc, x1, y1, x2, y2);
        p.contour2D = contour;
        return p;
    }

    private static void addFrameRow(ProjectModel m, int qty, double len, String desc) {
        if (qty <= 0) return;
        m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, qty, len, desc, 0, 0, 0, 0));
    }

    /** Guarda el contorno interior (antihorario) y separa las aristas rectas (paredes) de las curvas. */
    private static void finishPoly(ProjectModel m, List<double[]> verts, List<Boolean> curved) {
        int n = verts.size();
        m.shapeInnerPoly = verts.toArray(new double[0][]);
        m.shapeInnerCurved = new boolean[n];
        m.shapeStraightWalls.clear();
        for (int i = 0; i < n; i++) {
            m.shapeInnerCurved[i] = curved.get(i);
            if (curved.get(i)) continue;
            double[] a = verts.get(i);
            double[] b = verts.get((i + 1) % n);
            if (Math.hypot(b[0] - a[0], b[1] - a[1]) < 0.05) continue;
            m.shapeStraightWalls.add(new double[]{a[0], a[1], b[0], b[1]});
        }
    }

    private static void buildCustomShape(ProjectModel m) {
        double f = m.frameFaceCm;
        if (m.shape == ProjectModel.ShapeType.ARCH) {
            buildArchFrame(m, f);
        } else if (m.shape == ProjectModel.ShapeType.ROUNDED) {
            buildRoundedFrame(m, f);
        } else if (m.shape.isHelical()) {
            buildHelicalStep(m);
        } else if (m.shape.isStraightStair()) {
            buildStraightStep(m);
        } else {
            buildInclinedFrame(m, f);
        }
        m.clearSpacingCm = 0.0;
        m.centerToCenterSpacingCm = 0.0;
        m.spacingAdvisory = "Nota: 'tubo' = ángulo respecto al eje del perfil; 'tronz.' = escala de la tronzadora.";
        buildCustomInterior(m);
        if (m.shape.isStepStair() && !m.helAngleInverted) {
            // Lo que queda completamente debajo de la pestaña del angulo no se ve: no se dibuja ni se lista.
            removeHiddenUnderFlange(m);
        }
    }

    private static void buildArchFrame(ProjectModel m, double f) {
        double wOut = m.isOuterMeasure ? Math.max(15.0, m.widthCm) : Math.max(15.0, m.widthCm + 2.0 * f);
        wOut = Math.max(wOut, 2.0 * f + 4.0);
        double ro = wOut / 2.0;
        double ri = ro - f;
        double hRaw = m.isOuterMeasure ? m.heightCm : (m.heightCm + 2.0 * f);
        double hOut = Math.max(hRaw, ro + f + 2.0);
        double yb = -hOut / 2.0;
        double yc = hOut / 2.0 - ro;
        double yIn = yb + f;
        double cxm = ro - f / 2.0;
        m.innerWidthCm = 2.0 * ri;
        m.innerHeightCm = hOut - 2.0 * f;

        boolean mitre = m.frameMitreCut;
        double[][] cBottom;
        double[][] cRight;
        double[][] cLeft;
        if (mitre) {
            cBottom = new double[][]{{-ro, yb}, {ro, yb}, {ri, yIn}, {-ri, yIn}};
            cRight = new double[][]{{ri, yIn}, {ro, yb}, {ro, yc}, {ri, yc}};
            cLeft = new double[][]{{-ro, yb}, {-ri, yIn}, {-ri, yc}, {-ro, yc}};
        } else {
            cBottom = new double[][]{{-ro, yb}, {ro, yb}, {ro, yIn}, {-ro, yIn}};
            cRight = new double[][]{{ri, yIn}, {ro, yIn}, {ro, yc}, {ri, yc}};
            cLeft = new double[][]{{-ro, yIn}, {-ri, yIn}, {-ri, yc}, {-ro, yc}};
        }
        double sideLen = mitre ? (yc - yb) : (yc - yIn);
        String descBase = mitre ? "Ext. A/B: 45° tubo (45° tronz.) [Base]" : "Ext. A/B: 90° tubo (0° tronz.) [Base]";
        String descSide = mitre
                ? "Ext. Inf: 45° tubo (45° tronz.) | Ext. Sup: 90° tubo (0° tronz.) [Laterales]"
                : "Ext. A/B: 90° tubo (0° tronz.) [Laterales]";

        ProjectModel.CutPiece sB = makeStraightPiece(m, wOut, descBase, -cxm, yb + f / 2.0, cxm, yb + f / 2.0, cBottom);
        ProjectModel.CutPiece sR = makeStraightPiece(m, sideLen, descSide, cxm, yb + f / 2.0, cxm, yc, cRight);
        ProjectModel.CutPiece sA = makeArcPiece(m, 0.0, yc, ro, ri, 0.0, 180.0, arcDesc(m, 180.0, ro - f / 2.0),
                new double[]{0.0, 1.0});
        ProjectModel.CutPiece sL = makeStraightPiece(m, sideLen, descSide, -cxm, yc, -cxm, yb + f / 2.0, cLeft);
        m.outerSegments.add(sB);
        m.outerSegments.add(sR);
        m.outerSegments.add(sA);
        m.outerSegments.add(sL);
        addFrameRow(m, 1, wOut, descBase);
        addFrameRow(m, 2, sideLen, descSide);
        addFrameRow(m, 1, sA.lengthCm, sA.cutAngles);

        m.cornerAngleSummary = String.format(Locale.US,
                "Marco con arco de medio punto | Arco: radio del eje %s (tubo rolado) | %s",
                fmtLen(m, ro - f / 2.0),
                mitre ? "Esquinas de abajo: 45° tubo (Tronzadora: 45°)" : "Esquinas de abajo a tope: 90° (Tronzadora: 0°)");

        List<double[]> v = new ArrayList<>();
        List<Boolean> cv = new ArrayList<>();
        v.add(new double[]{-ri, yIn});
        cv.add(false);
        v.add(new double[]{ri, yIn});
        cv.add(false);
        int steps = 36;
        for (int k = 0; k <= steps; k++) {
            v.add(pol(0.0, yc, ri, 180.0 * k / steps));
            cv.add(k < steps);
        }
        finishPoly(m, v, cv);
    }

    private static void buildRoundedFrame(ProjectModel m, double f) {
        double wOut = m.isOuterMeasure ? Math.max(10.0, m.widthCm) : Math.max(10.0, m.widthCm + 2.0 * f);
        double hOut = m.isOuterMeasure ? Math.max(10.0, m.heightCm) : Math.max(10.0, m.heightCm + 2.0 * f);
        wOut = Math.max(wOut, 2.0 * f + 2.0);
        hOut = Math.max(hOut, 2.0 * f + 2.0);
        double hwO = wOut / 2.0;
        double hhO = hOut / 2.0;
        double rMax = Math.min(hwO, hhO);
        double rOut = Math.min(rMax, Math.max(f + 1.0, m.cornerRadiusCm));
        double rIn = Math.max(0.5, rOut - f);
        m.innerWidthCm = Math.max(1.0, wOut - 2.0 * f);
        m.innerHeightCm = Math.max(1.0, hOut - 2.0 * f);
        double ex = hwO - rOut;
        double ey = hhO - rOut;
        double lenH = wOut - 2.0 * rOut;
        double lenV = hOut - 2.0 * rOut;
        String descH = "Ext. A/B: 90° tubo (0° tronz.) [Cabezales]";
        String descV = "Ext. A/B: 90° tubo (0° tronz.) [Laterales]";
        boolean hasH = lenH > 0.5;
        boolean hasV = lenV > 0.5;
        double rcArc = (rOut + rIn) / 2.0;
        String dArc = arcDesc(m, 90.0, rcArc);

        List<ProjectModel.CutPiece> arcs = new ArrayList<>();
        if (hasH) {
            m.outerSegments.add(makeStraightPiece(m, lenH, descH, -ex, -hhO + f / 2.0, ex, -hhO + f / 2.0,
                    new double[][]{{-ex, -hhO}, {ex, -hhO}, {ex, -hhO + f}, {-ex, -hhO + f}}));
        }
        arcs.add(makeArcPiece(m, ex, -ey, rOut, rIn, 270.0, 360.0, dArc, new double[]{1.0, -1.0}));
        m.outerSegments.add(arcs.get(arcs.size() - 1));
        if (hasV) {
            m.outerSegments.add(makeStraightPiece(m, lenV, descV, hwO - f / 2.0, -ey, hwO - f / 2.0, ey,
                    new double[][]{{hwO - f, -ey}, {hwO, -ey}, {hwO, ey}, {hwO - f, ey}}));
        }
        arcs.add(makeArcPiece(m, ex, ey, rOut, rIn, 0.0, 90.0, dArc, new double[]{1.0, 1.0}));
        m.outerSegments.add(arcs.get(arcs.size() - 1));
        if (hasH) {
            m.outerSegments.add(makeStraightPiece(m, lenH, descH, ex, hhO - f / 2.0, -ex, hhO - f / 2.0,
                    new double[][]{{-ex, hhO - f}, {ex, hhO - f}, {ex, hhO}, {-ex, hhO}}));
        }
        arcs.add(makeArcPiece(m, -ex, ey, rOut, rIn, 90.0, 180.0, dArc, new double[]{-1.0, 1.0}));
        m.outerSegments.add(arcs.get(arcs.size() - 1));
        if (hasV) {
            m.outerSegments.add(makeStraightPiece(m, lenV, descV, -hwO + f / 2.0, ey, -hwO + f / 2.0, -ey,
                    new double[][]{{-hwO, -ey}, {-hwO + f, -ey}, {-hwO + f, ey}, {-hwO, ey}}));
        }
        arcs.add(makeArcPiece(m, -ex, -ey, rOut, rIn, 180.0, 270.0, dArc, new double[]{-1.0, -1.0}));
        m.outerSegments.add(arcs.get(arcs.size() - 1));

        if (hasH) addFrameRow(m, 2, lenH, descH);
        if (hasV) addFrameRow(m, 2, lenV, descV);
        addFrameRow(m, 4, arcs.get(0).lengthCm, dArc);

        m.cornerAngleSummary = String.format(Locale.US,
                "Marco con esquinas redondeadas | Radio exterior %s | Radio del eje (rolado) %s | Cortes rectos 90° (Tronzadora: 0°)",
                fmtLen(m, rOut), fmtLen(m, rcArc));

        List<double[]> v = new ArrayList<>();
        List<Boolean> cv = new ArrayList<>();
        double[][] centers = {{ex, -ey}, {ex, ey}, {-ex, ey}, {-ex, -ey}};
        double[] starts = {-90.0, 0.0, 90.0, 180.0};
        int st = 10;
        for (int k = 0; k < 4; k++) {
            for (int i = 0; i <= st; i++) {
                v.add(pol(centers[k][0], centers[k][1], rIn, starts[k] + 90.0 * i / st));
                cv.add(i < st);
            }
        }
        finishPoly(m, v, cv);
    }

    private static void buildInclinedFrame(ProjectModel m, double f) {
        double th = Math.max(25.0, Math.min(45.0, m.stairTiltDeg));
        m.stairTiltDeg = th;
        double rad = Math.toRadians(th);
        double cs = Math.cos(rad);
        double sn = Math.sin(rad);
        double tn = Math.tan(rad);
        double e = f / cs;
        m.railVertThickCm = e;
        // Ancho = largo del pasamanos medido sobre la inclinacion; Alto = altura vertical (a plomo) del marco.
        double len = m.isOuterMeasure ? m.widthCm : (m.widthCm + 2.0 * e);
        double hv = m.isOuterMeasure ? m.heightCm : (m.heightCm + 2.0 * e);
        len = Math.max(len, (2.0 * f + 6.0) / cs);
        hv = Math.max(hv, 2.0 * e + 6.0);
        double wx = len * cs;
        double rise = len * sn;
        double x0 = -wx / 2.0;
        double y0 = -(hv + rise) / 2.0;
        double[] A = {x0, y0};
        double[] B = {x0 + wx, y0 + rise};
        double[] C = {x0 + wx, y0 + rise + hv};
        double[] D = {x0, y0 + hv};
        double[] A2 = {x0 + f, y0 + f * tn + e};
        double[] B2 = {x0 + wx - f, y0 + (wx - f) * tn + e};
        double[] C2 = {x0 + wx - f, y0 + (wx - f) * tn + hv - e};
        double[] D2 = {x0 + f, y0 + f * tn + hv - e};
        m.innerWidthCm = wx - 2.0 * f;
        m.innerHeightCm = C2[1] - A2[1];

        buildPostedFrame(m, wx, hv, th);
    }

    private static String tagForRot(double rotDeg) {
        double a = Math.abs(rotDeg);
        if (Math.abs(a - 90.0) < 0.1) return "Vertical";
        if (a < 0.1) return "Horizontal";
        return "Diagonal";
    }

    private static String endsDesc(double angA, double angB, String tag) {
        if (Math.abs(angA - angB) < 0.05) {
            return String.format(Locale.US, "Ext. A/B: %s° tubo (%s° tronz.) [%s]",
                    angTxt(angA), angTxt(Math.abs(90.0 - angA)), tag);
        }
        return String.format(Locale.US, "Ext. A: %s° tubo (%s° tronz.) | Ext. B: %s° tubo (%s° tronz.) [%s]",
                angTxt(angA), angTxt(Math.abs(90.0 - angA)), angTxt(angB), angTxt(Math.abs(90.0 - angB)), tag);
    }

    /** Barras paralelas a rotDeg repartidas con la misma luz libre dentro de un contorno cualquiera (convexo). */
    /**
     * Barrotes que NO se generan (escalera helicoidal): indice i-1 = true si ese barrote completo queda tapado por la
     * pestaña del angulo en mas de la mitad. null = se generan todos.
     */
    private static boolean[] genSkip = null;

    /**
     * Contorno sobre el que se reparten los barrotes (null = el mismo contorno donde se recortan). En la escalera
     * helicoidal con el angulo de siempre se reparten entre los filos de las pestañas (lo que se ve desde arriba) y
     * despues se alargan por debajo de la pestaña hasta el ala que cuelga, asi quedan unidos al marco.
     */
    private static double[][] genSpan = null;

    /**
     * Escalera helicoidal con el angulo de siempre (la pestaña tapa por arriba) y relleno que no es solera: marca los
     * barrotes completos (antes de partirse en tramos) cuya cara, vista desde arriba, queda tapada A LO ANCHO en mas
     * de la mitad (su eje queda debajo de la pestaña) en casi todo su largo. Se decide por barrote entero, no por
     * tramo, para que los tramos que llegan al marco no se quiten y no queden piezas despegadas.
     */
    private static boolean[] hiddenBars(ProjectModel m, double[][] poly, double rotDeg, int count, double barW) {
        if (count <= 0 || !m.shape.isStepStair() || m.helAngleInverted || m.infillSolera) return null;
        double[][] open = m.helOpenPoly;
        if (open == null || open.length < 3) return null;
        double rad = Math.toRadians(rotDeg);
        double cosR = Math.cos(rad);
        double sinR = Math.sin(rad);
        int n = poly.length;
        double[][] rot = new double[n][2];
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            rot[i][0] = poly[i][0] * cosR + poly[i][1] * sinR;
            rot[i][1] = -poly[i][0] * sinR + poly[i][1] * cosR;
            minY = Math.min(minY, rot[i][1]);
            maxY = Math.max(maxY, rot[i][1]);
        }
        if (genSpan != null) {
            double[] ext = rotExtent(genSpan, cosR, sinR);
            minY = ext[0];
            maxY = ext[1];
        }
        double stepY = (maxY - minY) / (count + 1);
        boolean[] out = new boolean[count];
        boolean any = false;
        for (int i = 1; i <= count; i++) {
            double yLine = minY + i * stepY;
            double[] xr = intersectPolygonHorizontal(rot, yLine);
            if (xr == null || xr[1] - xr[0] <= 1.0) continue;
            ProjectModel.CutPiece t = new ProjectModel.CutPiece("Interior", "", 1, xr[1] - xr[0], "",
                    xr[0] * cosR - yLine * sinR, xr[0] * sinR + yLine * cosR,
                    xr[1] * cosR - yLine * sinR, xr[1] * sinR + yLine * cosR);
            // Tapado "a lo ancho": donde el eje del barrote queda debajo de la pestaña, la pestaña cubre mas de la
            // mitad de su cara vista desde arriba. Si casi todo el barrote esta asi, ya no se genera.
            if (centerSeenLen(t, open) < Math.max(1.0, barW)) {
                out[i - 1] = true;
                any = true;
            }
        }
        return any ? out : null;
    }

    /** Menor y mayor coordenada (girada) de un contorno: {min, max}. */
    private static double[] rotExtent(double[][] pts, double cosR, double sinR) {
        double lo = Double.MAX_VALUE;
        double hi = -Double.MAX_VALUE;
        for (double[] p : pts) {
            double y = -p[0] * sinR + p[1] * cosR;
            lo = Math.min(lo, y);
            hi = Math.max(hi, y);
        }
        return new double[]{lo, hi};
    }

    private static double addGenBars(ProjectModel m, double[][] poly, boolean[] curved, double rotDeg,
                                     int count, double barW, List<ProjectModel.CutPiece> against) {
        double rad = Math.toRadians(rotDeg);
        double cosR = Math.cos(rad);
        double sinR = Math.sin(rad);
        int n = poly.length;
        double[][] rot = new double[n][2];
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            rot[i][0] = poly[i][0] * cosR + poly[i][1] * sinR;
            rot[i][1] = -poly[i][0] * sinR + poly[i][1] * cosR;
            if (rot[i][1] < minY) minY = rot[i][1];
            if (rot[i][1] > maxY) maxY = rot[i][1];
        }
        if (genSpan != null) {
            double[] ext = rotExtent(genSpan, cosR, sinR);
            minY = ext[0];
            maxY = ext[1];
        }
        double stepY = (maxY - minY) / (count + 1);
        boolean[] altP = templatePlan(m, count);
        boolean mixedP = anyAlt(altP);
        double[] centersP = null;
        double mixedGap = 0.0;
        if (mixedP) {
            double[] gapBox = new double[1];
            centersP = uniformCenters(0.0, maxY - minY, widthsOf(m, altP), gapBox);
            mixedGap = gapBox[0];
        }
        String tag = tagForRot(rotDeg);
        boolean[] skip = genSkip;
        boolean[] shortP = shortPlan(m, count);
        for (int i = 1; i <= count; i++) {
            if (skip != null && i - 1 < skip.length && skip[i - 1]) continue;
            double yLine = mixedP ? (minY + centersP[i - 1]) : (minY + i * stepY);
            boolean altPiece = altP[i - 1];
            double pieceW = altPiece ? m.altFaceCm : barW;
            double[] xr = intersectPolygonHorizontal(rot, yLine);
            if (xr == null) continue;
            double len = xr[1] - xr[0];
            if (len <= 1.0) continue;
            double x1 = xr[0] * cosR - yLine * sinR;
            double y1 = xr[0] * sinR + yLine * cosR;
            double x2 = xr[1] * cosR - yLine * sinR;
            double y2 = xr[1] * sinR + yLine * cosR;
            double angA = endAngleAt(poly, curved, x1, y1, cosR, sinR);
            double angB = endAngleAt(poly, curved, x2, y2, cosR, sinR);
            if (shortP[i - 1] && addShortPair(m, x1, y1, x2, y2, angA, angB, pieceW,
                    against != null ? "Tramo" : tag, altPiece, against, barW / 2.0)) {
                continue;
            }
            if (against != null) {
                addSplitPiecesAB(m, x1, y1, x2, y2, against, barW / 2.0, angA, angB, "Tramo", altPiece);
                continue;
            }
            double tipA = (angA < 89.0) ? (pieceW / 2.0) / Math.tan(Math.toRadians(angA)) : 0.0;
            double tipB = (angB < 89.0) ? (pieceW / 2.0) / Math.tan(Math.toRadians(angB)) : 0.0;
            double realLen = len + Math.max(0.0, tipA) + Math.max(0.0, tipB);
            String desc = endsDesc(angA, angB, tag);
            m.innerSegments.add(newInterior(m, altPiece, realLen, desc, x1, y1, x2, y2));
            addListRow(m, altPiece, 1, realLen, desc);
        }
        return mixedP ? Math.max(0.0, mixedGap) : Math.max(0.0, stepY - barW);
    }

    /** Igual que addSplitPieces pero con un angulo distinto en cada punta de la barra (frente al marco). */
    private static void addSplitPiecesAB(ProjectModel m, double x1, double y1, double x2, double y2,
                                         List<ProjectModel.CutPiece> against, double halfBar,
                                         double angStart, double angEnd, String tag, boolean alt) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        if (len < 1.0) return;
        double ux = dx / len;
        double uy = dy / len;

        List<double[]> cuts = new ArrayList<>();
        for (ProjectModel.CutPiece q : against) {
            double qdx = q.x2 - q.x1;
            double qdy = q.y2 - q.y1;
            double ql = Math.hypot(qdx, qdy);
            if (ql < 0.1) continue;
            double qux = qdx / ql;
            double quy = qdy / ql;
            double qnx = -quy;
            double qny = qux;
            double denom = qnx * ux + qny * uy;
            if (Math.abs(denom) < 0.05) continue;
            double tc = (qnx * (q.x1 - x1) + qny * (q.y1 - y1)) / denom;
            double hx = x1 + ux * tc;
            double hy = y1 + uy * tc;
            double sQ = (hx - q.x1) * qux + (hy - q.y1) * quy;
            double hq = (m.faceOf(q) > 0.0) ? m.faceOf(q) / 2.0 : halfBar;
            if (sQ < -hq - 0.5 || sQ > ql + hq + 0.5) continue;
            double w = hq / Math.abs(denom);
            // Solo las piezas que cruzan este tramo (los tramos cortos no llegan a todas).
            if (tc + w < 0.0 || tc - w > len) continue;
            double ang = Math.toDegrees(Math.acos(Math.min(1.0, Math.abs(qux * ux + quy * uy))));
            cuts.add(new double[]{tc - w, tc + w, ang});
        }
        Collections.sort(cuts, (a, b) -> Double.compare(a[0], b[0]));

        int lid = 100000 + m.innerSegments.size();
        double cursor = 0.0;
        double startAng = angStart;
        for (double[] c : cuts) {
            if (c[1] <= cursor) continue;
            if (c[0] > cursor + 0.5) {
                emitSplit(m, x1, y1, ux, uy, cursor, c[0], startAng, c[2], tag, lid, alt);
            }
            cursor = c[1];
            startAng = c[2];
        }
        if (len - cursor > 0.5) {
            emitSplit(m, x1, y1, ux, uy, cursor, len, startAng, angEnd, tag, lid, alt);
        }
    }

    /** Rayos desde el centro hasta el borde (equis / pizza) dentro de un contorno cualquiera. */
    private static void addGenRays(ProjectModel m, double[][] poly, boolean[] curved, int rays, double startDeg,
                                   double hubR, boolean pizza) {
        double wedge = 360.0 / rays;
        double centerCut = wedge / 2.0;
        double centerSaw = 90.0 - centerCut;
        for (int i = 0; i < rays; i++) {
            double ang = startDeg + i * wedge;
            double ux = Math.cos(Math.toRadians(ang));
            double uy = Math.sin(Math.toRadians(ang));
            double dist = rayHitDistance(poly, ux, uy);
            if (dist <= hubR + 1.0) continue;
            double x1 = ux * hubR;
            double y1 = uy * hubR;
            double x2 = ux * dist;
            double y2 = uy * dist;
            double outer = endAngleAt(poly, curved, x2, y2, ux, uy);
            double len = dist - hubR;
            String desc = String.format(Locale.US,
                    "Centro: %s° tubo (%s° tronz.) | %s: %s° tubo (%s° tronz.)",
                    angTxt(centerCut), angTxt(centerSaw), pizza ? "Punta" : "Borde",
                    angTxt(outer), angTxt(Math.abs(90.0 - outer)));
            m.innerSegments.add(newInterior(m, false, len, desc, x1, y1, x2, y2));
            addListRow(m, false, 1, len, desc);
        }
    }

    private static void buildCustomInterior(ProjectModel m) {
        genSpan = (m.shape.isStepStair() && !m.helAngleInverted && m.helOpenPoly != null && m.helOpenPoly.length >= 3)
                ? m.helOpenPoly : null;
        genSkip = null;
        try {
            buildCustomInteriorIn(m);
        } finally {
            genSpan = null;
            genSkip = null;
        }
    }

    /** Extension del contorno sobre el que se reparten los barrotes (ver genSpan). */
    private static double spanExtent(double[][] poly, double rotDeg) {
        return polyExtent(genSpan != null ? genSpan : poly, rotDeg);
    }

    private static void buildCustomInteriorIn(ProjectModel m) {
        if (m.infillType == ProjectModel.InfillType.CUSTOM_BRUSH || m.infillType == ProjectModel.InfillType.NONE) return;
        double[][] poly = m.shapeInnerPoly;
        boolean[] curved = m.shapeInnerCurved;
        if (poly == null) return;
        int count = Math.max(0, m.infillCount);
        double barW = m.infillFaceCm;

        if (m.infillType == ProjectModel.InfillType.CROSS_HV) {
            double extV = spanExtent(poly, 90.0);
            double extH = spanExtent(poly, 0.0);
            int nV;
            int nH;
            if (m.enableSecondDirection) {
                nV = clampCountC(m, false, count, extV, fitWidth(m, barW));
                nH = clampCountC(m, true, Math.max(0, m.secondCount), extH, fitWidth(m, barW));
            } else {
                nV = clampCountC(m, false, count, Math.min(extV, extH), fitWidth(m, barW));
                nH = nV;
            }
            int s0 = m.innerSegments.size();
            genSkip = hiddenBars(m, poly, 90.0, nV, barW);
            double gapV = nV > 0 ? addGenBars(m, poly, curved, 90.0, nV, barW, null) : -1.0;
            List<ProjectModel.CutPiece> fullV = new ArrayList<>(m.innerSegments.subList(s0, m.innerSegments.size()));
            genSkip = hiddenBars(m, poly, 0.0, nH, barW);
            double gapH = nH > 0 ? addGenBars(m, poly, curved, 0.0, nH, barW, fullV) : -1.0;
            genSkip = null;
            applyGridSpacing(m, nV, nH, gapV, gapH, barW);
            if (nV == 1 && nH == 1) m.spacingAdvisory = "Cruz (+): 1 vertical entera y 1 horizontal en 2 tramos.";
            return;
        }
        if (m.infillType == ProjectModel.InfillType.CROSS_X) {
            addGenRays(m, poly, curved, Math.max(4, count), 45.0, 0.0, false);
            m.spacingAdvisory = "Equis (X): piezas desde el centro hasta el marco.";
            return;
        }
        if (m.infillType == ProjectModel.InfillType.PIZZA_RADIAL) {
            double hubR = hubRadius(m, barW);
            addGenRays(m, poly, curved, Math.max(3, count), 90.0, hubR, true);
            m.spacingAdvisory = "Radial (pizza): piezas desde el centro hasta el marco.";
            return;
        }

        boolean s2On = m.enableSecondDirection && m.secondCount > 0;
        boolean s2Capable = m.infillType == ProjectModel.InfillType.VERTICAL
                || m.infillType == ProjectModel.InfillType.HORIZONTAL
                || m.infillType == ProjectModel.InfillType.DIAGONAL;
        if (!s2Capable) return;
        if (count == 0 && !s2On) {
            m.spacingAdvisory = "Agrega barrotes para calcular la separación.";
            return;
        }
        double rotDeg = 0.0;
        double otherRot = 90.0;
        if (m.infillType == ProjectModel.InfillType.VERTICAL) {
            rotDeg = 90.0;
            otherRot = 0.0;
        } else if (m.infillType == ProjectModel.InfillType.DIAGONAL) {
            rotDeg = 45.0;
            otherRot = -45.0;
        }
        if (m.shape.isStepStair()) {
            // Escaleras de peldaños: el boton de inclinacion gira los barrotes del peldaño.
            rotDeg += m.helBarTiltDeg;
            otherRot += m.helBarTiltDeg;
        }
        count = clampCountC(m, false, count, spanExtent(poly, rotDeg), fitWidth(m, barW));
        List<ProjectModel.CutPiece> full = new ArrayList<>();
        if (count > 0) {
            double span = spanExtent(poly, rotDeg);
            genSkip = hiddenBars(m, poly, rotDeg, count, barW);
            double gap = addGenBars(m, poly, curved, rotDeg, count, barW, null);
            genSkip = null;
            m.clearSpacingCm = gap;
            m.centerToCenterSpacingCm = gap + barW;
            updateSpacingAdvisory(m, gap, span, barW);
            full.addAll(m.innerSegments);
        }
        if (s2On) {
            int c2 = clampCountC(m, true, m.secondCount, spanExtent(poly, otherRot), fitWidth(m, barW));
            if (c2 > 0) {
                genSkip = hiddenBars(m, poly, otherRot, c2, barW);
                double g2 = addGenBars(m, poly, curved, otherRot, c2, barW, full);
                genSkip = null;
                if (m.infillType != ProjectModel.InfillType.DIAGONAL) {
                    m.clearSpacingSecondCm = g2;
                    appendSecondAdvisory(m);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Postes de anclaje (barandal de escalera) y sus placas
    // ------------------------------------------------------------------

    private static void addAnchorPlate(ProjectModel m, ProjectModel.CutPiece post, ProjectModel.MatSpec sp) {
        double face = (sp != null) ? sp.faceCm : m.faceOf(post);
        double depth = (sp != null) ? sp.depthCm : m.depthOf(post);
        ProjectModel.Plate pl = new ProjectModel.Plate();
        pl.cx = post.x1;
        pl.cy = post.y1;
        pl.widthCm = Math.max(0.3, face) + 2.0 * ProjectModel.PLATE_OVERHANG_CM;
        pl.depthCm = Math.max(0.3, depth) + 2.0 * ProjectModel.PLATE_OVERHANG_CM;
        pl.thickCm = m.plateThickCm;
        m.plates.add(pl);
    }

    /** Una fila por tamano de placa en la lista de cortes (P1, P2...), sin tocar el resto de la lista. */
    // ------------------------------------------------------------------
    // Pieza del centro del modo radial: tubo redondo o aro de PTR rolado (del catalogo)
    // ------------------------------------------------------------------

    /** Ancho del aro de PTR visto de frente (cm): la cara angosta, o la ancha si se pidio la cara ancha al frente. */
    static double hubRingFaceCm(ProjectModel m) {
        double a = Math.max(m.hubSideAIn, m.hubSideBIn);
        double b = Math.min(m.hubSideAIn, m.hubSideBIn);
        return (m.hubWide ? a : b) * INCH_TO_CM;
    }

    /** Fondo del aro de PTR (cm): el otro lado del perfil. */
    static double hubRingDepthCm(ProjectModel m) {
        double a = Math.max(m.hubSideAIn, m.hubSideBIn);
        double b = Math.min(m.hubSideAIn, m.hubSideBIn);
        return (m.hubWide ? b : a) * INCH_TO_CM;
    }

    /** Radio exterior (cm) de la pieza del centro elegida (0 = sin pieza o sin modo radial). */
    static double hubPieceOuterR(ProjectModel m) {
        if (m.infillType != ProjectModel.InfillType.PIZZA_RADIAL || m.shape.isStepStair() || m.shape.isCube()
                || DoorLeaves.on(m)) {
            return 0.0;
        }
        if (m.hubPieceType == 1) return Math.max(0.3, m.hubSideAIn * INCH_TO_CM / 2.0);
        if (m.hubPieceType == 2) return Math.max(hubRingFaceCm(m) + 0.5, m.hubRingDiamCm / 2.0);
        return 0.0;
    }

    /**
     * Hasta donde llegan los postes del modo radial (radio, cm): el nucleo (si se muestra) o la pieza del centro, el
     * que sea mayor. Con una pieza mas grande que el nucleo los postes se acortan para que la pieza entre justo.
     */
    static double hubRadius(ProjectModel m, double barW) {
        double r = m.showCenterHubCircle ? Math.max(barW * 0.5, m.centerHubDiameterCm / 2.0) : 0.0;
        return Math.max(r, hubPieceOuterR(m));
    }

    /** Largo de la pieza del centro: el tramo del tubo (fondo) o el aro medido por su eje. */
    static double hubCutLen(ProjectModel m) {
        ProjectModel.HubPiece h = m.hubPiece;
        if (h == null) return 0.0;
        if (h.type == 1) return h.depth;
        return Math.PI * Math.max(1.0, h.rOut + h.rIn);
    }

    /** Arma la pieza del centro (si hay postes del modo radial) y deja los postes a tope contra ella. */
    private static void buildHubPiece(ProjectModel m) {
        double rOut = hubPieceOuterR(m);
        if (rOut <= 0.0) return;
        boolean rays = false;
        for (ProjectModel.CutPiece p : m.innerSegments) {
            if (p.sourceStrokeIndex < 0 && !p.anchorPost && !p.solera && "Interior".equals(p.group)) rays = true;
        }
        if (!rays) return;
        ProjectModel.HubPiece h = new ProjectModel.HubPiece();
        h.type = m.hubPieceType;
        h.rOut = rOut;
        if (h.type == 1) {
            h.rIn = Math.max(0.1, rOut - Math.max(0.05, m.hubWallMm / 10.0));
            h.depth = Math.max(0.3, Math.max(m.frameDepthCm, m.infillDepthCm));
        } else {
            h.rIn = Math.max(0.1, rOut - hubRingFaceCm(m));
            h.depth = Math.max(0.3, hubRingDepthCm(m));
        }
        h.label = "C1";
        m.hubPiece = h;
        // Si la pieza es mas grande que el nucleo, los postes llegan a tope contra ella (no se cortan a inglete).
        if (rOut + 1e-6 >= hubRadius(m, m.infillFaceCm) - 1e-6) {
            String what = h.type == 1 ? "el tubo del centro" : "el aro del centro";
            for (ProjectModel.CutPiece p : m.innerSegments) retopCenter(p, what);
            for (ProjectModel.CutPiece p : m.cutList) {
                if ("Interior".equals(p.group)) retopCenter(p, what);
            }
        }
    }

    private static void retopCenter(ProjectModel.CutPiece p, String what) {
        if (p.anchorPost || p.solera || p.cutAngles == null || !p.cutAngles.startsWith("Centro:")) return;
        int bar = p.cutAngles.indexOf('|');
        String rest = bar >= 0 ? p.cutAngles.substring(bar) : "";
        p.cutAngles = "Centro: 90° tubo (0° tronz.), a tope contra " + what + " (ajustar a la curva) " + rest.trim();
    }

    /** Renglon de la pieza del centro en la lista de cortes (al final, con su clave C1). */
    private static void addHubRow(ProjectModel m) {
        ProjectModel.HubPiece h = m.hubPiece;
        if (h == null) return;
        String desc;
        if (h.type == 1) {
            desc = String.format(Locale.US,
                    "Tubo del centro: %s, Ø ext. %s, tramo de %s (fondo del marco) | Corte recto 90° (0° tronz.) | Va al centro, los postes llegan a tope contra el tubo",
                    m.hubDesc, fmtLen(m, 2.0 * h.rOut), fmtLen(m, h.depth));
        } else {
            desc = String.format(Locale.US,
                    "Aro de PTR rolado (%s): Ø ext. %s | Ø int. %s | Radio de rolado (eje) %s | Corte recto 90° y soldar a tope | Va al centro, los postes llegan a tope por fuera del aro",
                    m.hubDesc, fmtLen(m, 2.0 * h.rOut), fmtLen(m, 2.0 * h.rIn), fmtLen(m, (h.rOut + h.rIn) / 2.0));
        }
        ProjectModel.CutPiece row = new ProjectModel.CutPiece("Centro", m.hubProfileName, 1, hubCutLen(m), desc,
                0, 0, 0, 0);
        row.label = h.label;
        row.number = 1;
        m.cutList.add(row);
    }

    private static void addPlateRows(ProjectModel m) {
        if (m.plates.isEmpty()) return;
        List<double[]> kinds = new ArrayList<>();
        for (ProjectModel.Plate p : m.plates) {
            if (p.cap) continue;
            boolean found = false;
            for (double[] k : kinds) {
                if (Math.abs(k[0] - p.widthCm) < 0.05 && Math.abs(k[1] - p.depthCm) < 0.05) {
                    k[2] += 1.0;
                    found = true;
                    break;
                }
            }
            if (!found) kinds.add(new double[]{p.widthCm, p.depthCm, 1.0});
        }
        Collections.sort(kinds, (a, b) -> {
            int c = Double.compare(a[0] * a[1], b[0] * b[1]);
            return c != 0 ? c : Double.compare(a[0], b[0]);
        });
        for (int i = 0; i < kinds.size(); i++) {
            double[] k = kinds.get(i);
            String label = "P" + (i + 1);
            for (ProjectModel.Plate p : m.plates) {
                if (!p.cap && Math.abs(k[0] - p.widthCm) < 0.05 && Math.abs(k[1] - p.depthCm) < 0.05) p.label = label;
            }
            String desc = String.format(Locale.US,
                    "Placa de acero %s: %s x %s | Sobresale 1\" (2.54 cm) a cada lado del poste | Corte recto, soldar al pie del poste",
                    plateThickLabel(m), fmtLen(m, k[0]), fmtLen(m, k[1]));
            ProjectModel.CutPiece row = new ProjectModel.CutPiece("Placa", "Placa acero " + plateThickName(m),
                    (int) Math.round(k[2]), Math.max(k[0], k[1]), desc, 0, 0, 0, 0);
            row.number = i + 1;
            row.label = label;
            m.cutList.add(row);
        }
        int caps = 0;
        double cw = 0.0;
        double cd = 0.0;
        for (ProjectModel.Plate p : m.plates) {
            if (!p.cap) continue;
            caps++;
            cw = Math.max(cw, p.widthCm);
            cd = Math.max(cd, p.depthCm);
        }
        if (caps > 0) {
            String descC = String.format(Locale.US,
                    "Tapa de acero 1/8\" (3.18 mm): %s x %s | Corte recto, soldar sobre la punta del poste para tapar el hueco del tubo",
                    fmtLen(m, cw), fmtLen(m, cd));
            ProjectModel.CutPiece rowC = new ProjectModel.CutPiece("Placa", "Tapa acero 1/8\"", caps,
                    Math.max(cw, cd), descC, 0, 0, 0, 0);
            rowC.number = kinds.size() + 1;
            rowC.label = "C1";
            m.cutList.add(rowC);
        }
    }

    // ------------------------------------------------------------------
    // Marco poligonal (hexagono / octagono / circulo) y soleras
    // ------------------------------------------------------------------

    /** Poligono interior del marco durante el calculo del pincel (null = rectangulo / puerta). */
    private static double[][] curPoly = null;
    /** Radio interior del aro cuando el marco es circular (0 = no aplica). */
    private static double curCircleR = 0.0;

    private static double[][] innerPolygonOf(ProjectModel m) {
        if (m.shape.isBoxShape() || m.shape.isCube()) return null;
        if (m.shape.isCustomPoly()) return m.shapeInnerPoly;
        int n = m.shape.sides;
        double f = m.frameFaceCm;
        double spanOut = m.isOuterMeasure ? Math.max(15.0, m.widthCm) : Math.max(15.0, m.widthCm + 2.0 * f);
        double apothemIn = Math.max(2.0, spanOut / 2.0 - f);
        double radiusIn = apothemIn / Math.cos(Math.PI / n);
        double startAngle = (n == 6) ? 0.0 : (Math.PI / n);
        double[][] v = new double[n][2];
        for (int i = 0; i < n; i++) {
            double ang = startAngle + i * (2.0 * Math.PI / n);
            v[i][0] = radiusIn * Math.cos(ang);
            v[i][1] = radiusIn * Math.sin(ang);
        }
        return v;
    }

    private static boolean insidePoly(double px, double py) {
        if (curPoly == null) return true;
        int n = curPoly.length;
        for (int i = 0; i < n; i++) {
            double ax = curPoly[i][0], ay = curPoly[i][1];
            double bx = curPoly[(i + 1) % n][0], by = curPoly[(i + 1) % n][1];
            double len = Math.hypot(bx - ax, by - ay);
            if (len < 1e-9) continue;
            double cross = ((bx - ax) * (py - ay) - (by - ay) * (px - ax)) / len;
            if (cross < -1e-6) return false;
        }
        return true;
    }

    private static double[] reflectAcross(double x, double y, double dux, double duy) {
        double d = x * dux + y * duy;
        return new double[]{x - 2.0 * d * dux, y - 2.0 * d * duy};
    }

    private static boolean nearPt(double x, double y, double[] p, double tol) {
        return Math.hypot(x - p[0], y - p[1]) <= tol;
    }

    private static class SolHits {
        final List<ProjectModel.CutPiece> group = new ArrayList<>();
        double lo = 0.0;
        double hi = 0.0;
    }

    /** Postes que cruza la linea de la solera: se toma el grupo (mismo trazo) del poste mas cercano al punto dibujado. */
    private static SolHits solHits(ProjectModel m, double px, double py, double snx, double sny,
                                   double sux, double suy, double face) {
        List<ProjectModel.CutPiece> pcs = new ArrayList<>();
        List<double[]> info = new ArrayList<>();
        double bestAbs = Double.MAX_VALUE;
        int bestStroke = -1;
        double hf = face / 2.0;
        for (ProjectModel.CutPiece q : m.innerSegments) {
            if (q.solera || q.sourceStrokeIndex < 0) continue;
            double qdx = q.x2 - q.x1, qdy = q.y2 - q.y1;
            double ql = Math.hypot(qdx, qdy);
            if (ql < 0.5) continue;
            double d1 = snx * (q.x1 - px) + sny * (q.y1 - py);
            double d2 = snx * (q.x2 - px) + sny * (q.y2 - py);
            boolean cross = (d1 <= 0 && d2 >= 0) || (d1 >= 0 && d2 <= 0);
            if (!cross && Math.min(Math.abs(d1), Math.abs(d2)) > hf) continue;
            if (Math.abs(d1 - d2) < 1e-6) continue;
            double t = clamp(d1 / (d1 - d2), 0.0, 1.0);
            double ix = q.x1 + qdx * t, iy = q.y1 + qdy * t;
            double proj = (ix - px) * sux + (iy - py) * suy;
            double sinT = Math.abs((qdx / ql) * suy - (qdy / ql) * sux);
            double halfExt = Math.max(0.25, m.faceOf(q) / 2.0) / Math.max(sinT, 0.35);
            pcs.add(q);
            info.add(new double[]{proj, halfExt});
            if (Math.abs(proj) < bestAbs) {
                bestAbs = Math.abs(proj);
                bestStroke = q.sourceStrokeIndex;
            }
        }
        SolHits r = new SolHits();
        boolean first = true;
        for (int i = 0; i < pcs.size(); i++) {
            if (pcs.get(i).sourceStrokeIndex != bestStroke) continue;
            r.group.add(pcs.get(i));
            double lo = info.get(i)[0] - info.get(i)[1];
            double hi = info.get(i)[0] + info.get(i)[1];
            if (first) {
                r.lo = lo;
                r.hi = hi;
                first = false;
            } else {
                r.lo = Math.min(r.lo, lo);
                r.hi = Math.max(r.hi, hi);
            }
        }
        return r;
    }

    /**
     * Solera: UNA sola pieza entera, detras de los postes, en el punto exacto donde se dibujo.
     * Cruza de lado a lado el grupo de postes que atraviesa. Si hay un grupo identico al otro extremo
     * (arriba/abajo o izquierda/derecha), se coloca automaticamente una solera en espejo (pieza #2).
     * stroke.distAdjCm acerca / aleja ambas del marco al mismo tiempo.
     */
    private static void appendSolera(ProjectModel m, int idx, ProjectModel.CustomStroke stroke,
                                     ProjectModel.MatSpec sp, double hw, double hh, List<double[]> frameWalls) {
        double[] p0 = stroke.pointsCm.get(0);
        double[] p1 = stroke.pointsCm.get(stroke.pointsCm.size() - 1);
        double dx = p1[0] - p0[0];
        double dy = p1[1] - p0[1];
        double[] cs = clipSegmentToBox(p0[0], p0[1], p1[0], p1[1], -hw + 0.1, hw - 0.1, -hh + 0.1, hh - 0.1);
        double mx = (cs != null) ? 0.5 * (cs[0] + cs[2]) : 0.5 * (p0[0] + p1[0]);
        double my = (cs != null) ? 0.5 * (cs[1] + cs[3]) : 0.5 * (p0[1] + p1[1]);
        double snapped = snapToNearest45(Math.toDegrees(Math.atan2(dy, dx)));
        double rad = Math.toRadians(snapped + stroke.angleOffsetDeg + m.brushTiltAdjustDeg);
        double sux = Math.cos(rad), suy = Math.sin(rad);
        double snx = -suy, sny = sux;
        double face = Math.max(0.3, sp.faceCm);
        double maxRay = Math.hypot(hw, hh) * 4.0;

        double side = (mx * snx + my * sny) >= 0.0 ? 1.0 : -1.0;
        double adj = stroke.distAdjCm;
        // Limites del ajuste: no pasar del marco, no cruzar al lado opuesto y seguir cruzando el grupo de postes.
        double[] fwd = trimRayAgainstWalls(mx, my, side * snx, side * sny, maxRay, frameWalls);
        double adjMin = -Math.max(0.0, fwd[0] - face / 2.0);
        double adjMax = Math.max(0.0, fwd[1] - face / 2.0);
        SolHits h0 = solHits(m, mx, my, snx, sny, sux, suy, face);
        if (!h0.group.isEmpty()) {
            double cLo = -Double.MAX_VALUE, cHi = Double.MAX_VALUE;
            for (ProjectModel.CutPiece g : h0.group) {
                double c1 = snx * (g.x1 - mx) + sny * (g.y1 - my);
                double c2 = snx * (g.x2 - mx) + sny * (g.y2 - my);
                cLo = Math.max(cLo, Math.min(c1, c2));
                cHi = Math.min(cHi, Math.max(c1, c2));
            }
            cLo += face / 2.0;
            cHi -= face / 2.0;
            if (cHi < cLo) {
                cLo = 0.5 * (cLo + cHi);
                cHi = cLo;
            }
            // p = m - side*n*adj  ->  coordenada c = -side*adj
            double a1 = -side * cLo, a2 = -side * cHi;
            double gMin = Math.min(a1, a2), gMax = Math.max(a1, a2);
            adjMin = Math.max(adjMin, gMin);
            adjMax = Math.min(adjMax, gMax);
            if (adjMin > adjMax) adjMax = adjMin;
        }
        adj = Math.max(adjMin, Math.min(adjMax, adj));
        double px = mx - snx * side * adj;
        double py = my - sny * side * adj;
        double dist = Math.max(0.0, fwd[0] - face / 2.0 + adj);

        SolHits hits = solHits(m, px, py, snx, sny, sux, suy, face);

        boolean mirror = false;
        double dux = 0.0, duy = 0.0;
        if (!hits.group.isEmpty()) {
            boolean allShort = true;
            for (ProjectModel.CutPiece g : hits.group) if (!g.shortPost) allShort = false;
            ProjectModel.CutPiece g0 = hits.group.get(0);
            double gl = Math.hypot(g0.x2 - g0.x1, g0.y2 - g0.y1);
            if (allShort && gl > 0.1) {
                dux = (g0.x2 - g0.x1) / gl;
                duy = (g0.y2 - g0.y1) / gl;
                mirror = true;
                for (ProjectModel.CutPiece g : hits.group) {
                    double[] r1 = reflectAcross(g.x1, g.y1, dux, duy);
                    double[] r2 = reflectAcross(g.x2, g.y2, dux, duy);
                    boolean found = false;
                    for (ProjectModel.CutPiece h : m.innerSegments) {
                        if (h == g || h.solera || h.sourceStrokeIndex < 0 || !h.shortPost) continue;
                        if (Math.abs(m.faceOf(h) - m.faceOf(g)) > 0.05) continue;
                        boolean a = nearPt(h.x1, h.y1, r1, 1.5) && nearPt(h.x2, h.y2, r2, 1.5);
                        boolean b = nearPt(h.x1, h.y1, r2, 1.5) && nearPt(h.x2, h.y2, r1, 1.5);
                        if (a || b) {
                            found = true;
                            break;
                        }
                    }
                    if (!found) {
                        mirror = false;
                        break;
                    }
                }
                if (mirror) {
                    double need = face / 2.0 + 0.1;
                    double sd = Math.abs(px * dux + py * duy);
                    double ndot = Math.abs(snx * dux + sny * duy);
                    if (sd < need) {
                        if (ndot > 0.3) {
                            adj -= (need - sd) / ndot;
                            px = mx - snx * side * adj;
                            py = my - sny * side * adj;
                            hits = solHits(m, px, py, snx, sny, sux, suy, face);
                        } else {
                            mirror = false;
                        }
                    }
                }
            }
        }

        double[] ft = trimRayAgainstWalls(px, py, sux, suy, maxRay, frameWalls);
        double lo, hi;
        if (!hits.group.isEmpty()) {
            lo = hits.lo;
            hi = hits.hi;
        } else {
            lo = -ft[1];
            hi = ft[0];
        }
        lo = Math.max(lo, -ft[1]);
        hi = Math.min(hi, ft[0]);

        double[] toFrame2 = trimRayAgainstWalls(px, py, side * snx, side * sny, maxRay, frameWalls);
        dist = Math.max(0.0, toFrame2[0] - face / 2.0);
        stroke.distAdjCm = adj;
        m.soleraActiveIndex = idx;
        m.soleraDistCm = dist;
        m.soleraMirrored = mirror;

        double len = hi - lo;
        if (len < 0.8) return;
        double ax = px + sux * lo, ay = py + suy * lo;
        double bx = px + sux * hi, by = py + suy * hi;
        String desc = String.format(Locale.US,
                "Ext. A: 90.0 deg tubo (0.0 deg tronz.) | Ext. B: 90.0 deg tubo (0.0 deg tronz.) [Solera entera #%d]", idx + 1);
        if (!stroke.skippedIndices.contains(1)) {
            addPieceSpec(m, idx, 1, len, desc, ax, ay, bx, by, false, sp, false, true);
        }
        if (mirror && !stroke.skippedIndices.contains(2)) {
            double[] ra = reflectAcross(ax, ay, dux, duy);
            double[] rb = reflectAcross(bx, by, dux, duy);
            addPieceSpec(m, idx, 2, len, desc, ra[0], ra[1], rb[0], rb[1], false, sp, false, true);
        }
    }

    private static class CellRegion {
        final double step;
        final List<double[]> openPoints = new ArrayList<>();
        final double centroidX;
        final double centroidY;

        CellRegion(double step, List<double[]> pts, double cx, double cy) {
            this.step = step;
            this.openPoints.addAll(pts);
            this.centroidX = cx;
            this.centroidY = cy;
        }

        boolean[][] grid;
        int gCols, gRows;
        double gDx, gDy, gHw, gHh;

        void setGrid(boolean[][] g, int cols, int rows, double dx, double dy, double hw, double hh) {
            grid = g;
            gCols = cols;
            gRows = rows;
            gDx = dx;
            gDy = dy;
            gHw = hw;
            gHh = hh;
        }

        /** true si el punto esta dentro del espacio libre conectado donde se creo el grupo. */
        boolean contains(double px, double py) {
            if (grid == null) return true;
            int ix = (int) Math.floor((px + gHw) / gDx);
            int iy = (int) Math.floor((py + gHh) / gDy);
            if (ix < 0 || ix >= gCols || iy < 0 || iy >= gRows) return false;
            return grid[ix][iy];
        }

        /** Recorta el largo (+/-) de un poste para que no se salga a un espacio vecino. Devuelve {posT, negT}. */
        double[] limitAlong(double ax, double ay, double ux, double uy, double posT, double negT) {
            if (grid == null) return new double[]{posT, negT};
            double st = Math.max(0.2, Math.min(gDx, gDy) * 0.5);
            double slack = Math.max(step, Math.max(gDx, gDy)) * 1.5;
            double newPos = posT;
            double newNeg = negT;
            double t = 0.0;
            while (t < posT) {
                t += st;
                if (!contains(ax + ux * t, ay + uy * t)) {
                    double reach = Math.max(0.0, t - st);
                    if (reach < posT - slack) newPos = reach + st * 0.5;
                    break;
                }
            }
            t = 0.0;
            while (t < negT) {
                t += st;
                if (!contains(ax - ux * t, ay - uy * t)) {
                    double reach = Math.max(0.0, t - st);
                    if (reach < negT - slack) newNeg = reach + st * 0.5;
                    break;
                }
            }
            return new double[]{newPos, newNeg};
        }

        double[] projectBounds(double nx, double ny, double effHalfBar) {
            if (openPoints.isEmpty()) {
                return new double[]{-effHalfBar, effHalfBar};
            }
            double minP = Double.POSITIVE_INFINITY;
            double maxP = Double.NEGATIVE_INFINITY;
            double pad = step * 0.5;
            for (double[] pt : openPoints) {
                double pr = nx * pt[0] + ny * pt[1];
                if (pr - pad < minP) minP = pr - pad;
                if (pr + pad > maxP) maxP = pr + pad;
            }
            if (maxP - minP < effHalfBar * 2.0) {
                double mid = 0.5 * (minP + maxP);
                return new double[]{mid - effHalfBar, mid + effHalfBar};
            }
            return new double[]{minP, maxP};
        }

        double[] findBestAnchorAtProj(double targetProj, double ux, double uy, double nx, double ny,
                                      List<double[]> walls, double effHalfBar) {
            if (openPoints.isEmpty()) return null;
            double tol = Math.max(step * 1.15, 0.75);
            double minAlong = Double.POSITIVE_INFINITY;
            double maxAlong = Double.NEGATIVE_INFINITY;
            List<double[]> band = new ArrayList<>();

            for (double[] pt : openPoints) {
                double pr = nx * pt[0] + ny * pt[1];
                if (Math.abs(pr - targetProj) <= tol) {
                    band.add(pt);
                    double al = ux * pt[0] + uy * pt[1];
                    if (al < minAlong) minAlong = al;
                    if (al > maxAlong) maxAlong = al;
                }
            }
            if (band.isEmpty()) return null;

            double midAlong = 0.5 * (minAlong + maxAlong);
            double probe = Math.max(0.15, Math.min(effHalfBar * 0.45, 0.45));

            double candX = nx * targetProj + ux * midAlong;
            double candY = ny * targetProj + uy * midAlong;
            if (contains(candX, candY) && !hitsWallSegments(candX, candY, walls, probe)) {
                return new double[]{candX, candY};
            }

            double[] best = null;
            double bestScore = Double.MAX_VALUE;
            for (double[] pt : band) {
                if (hitsWallSegments(pt[0], pt[1], walls, probe)) continue;
                double prDiff = Math.abs((nx * pt[0] + ny * pt[1]) - targetProj);
                double alDiff = Math.abs((ux * pt[0] + uy * pt[1]) - midAlong);
                double score = prDiff * 4.0 + alDiff;
                if (score < bestScore) {
                    bestScore = score;
                    best = new double[]{pt[0], pt[1]};
                }
            }
            return best;
        }
    }

    private static CellRegion buildConnectedCellRegion(double seedX, double seedY,
                                                       double hw, double hh,
                                                       List<double[]> walls, double effHalfBar) {
        double maxSide = Math.max(hw * 2.0, hh * 2.0);
        double step = Math.max(0.4, Math.min(1.0, maxSide / 110.0));
        int cols = Math.max(4, (int) Math.ceil((hw * 2.0) / step));
        int rows = Math.max(4, (int) Math.ceil((hh * 2.0) / step));
        double dx = (hw * 2.0) / cols;
        double dy = (hh * 2.0) / rows;
        double cellStep = Math.min(dx, dy);
        double wallBlockRadius = 0.05; // el marco no bloquea; cada poste interior bloquea con su medio ancho (w[4])

        boolean[][] blocked = new boolean[cols][rows];
        for (int ix = 0; ix < cols; ix++) {
            double px = -hw + (ix + 0.5) * dx;
            for (int iy = 0; iy < rows; iy++) {
                double py = -hh + (iy + 0.5) * dy;
                blocked[ix][iy] = hitsWallSegments(px, py, walls, wallBlockRadius) || !insidePoly(px, py);
            }
        }

        int sx = Math.max(0, Math.min(cols - 1, (int) Math.floor((seedX + hw) / dx)));
        int sy = Math.max(0, Math.min(rows - 1, (int) Math.floor((seedY + hh) / dy)));

        if (blocked[sx][sy]) {
            int bestX = sx, bestY = sy;
            double bestD = Double.MAX_VALUE;
            for (int ix = 0; ix < cols; ix++) {
                double px = -hw + (ix + 0.5) * dx;
                for (int iy = 0; iy < rows; iy++) {
                    if (blocked[ix][iy]) continue;
                    double py = -hh + (iy + 0.5) * dy;
                    double d = Math.hypot(px - seedX, py - seedY);
                    if (d < bestD) {
                        bestD = d;
                        bestX = ix;
                        bestY = iy;
                    }
                }
            }
            sx = bestX;
            sy = bestY;
        }

        boolean[][] visited = new boolean[cols][rows];
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        List<double[]> pts = new ArrayList<>();

        if (!blocked[sx][sy]) {
            visited[sx][sy] = true;
            queue.add(new int[]{sx, sy});
        }

        double sumX = 0.0;
        double sumY = 0.0;
        int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

        while (!queue.isEmpty()) {
            int[] cur = queue.poll();
            int cx = cur[0];
            int cy = cur[1];
            double px = -hw + (cx + 0.5) * dx;
            double py = -hh + (cy + 0.5) * dy;
            pts.add(new double[]{px, py});
            sumX += px;
            sumY += py;

            for (int[] d : dirs) {
                int nxIdx = cx + d[0];
                int nyIdx = cy + d[1];
                if (nxIdx < 0 || nxIdx >= cols || nyIdx < 0 || nyIdx >= rows) continue;
                if (visited[nxIdx][nyIdx] || blocked[nxIdx][nyIdx]) continue;
                visited[nxIdx][nyIdx] = true;
                queue.add(new int[]{nxIdx, nyIdx});
            }
        }

        if (pts.isEmpty()) {
            pts.add(new double[]{seedX, seedY});
            return new CellRegion(cellStep, pts, seedX, seedY);
        }
        CellRegion region = new CellRegion(cellStep, pts, sumX / pts.size(), sumY / pts.size());
        region.setGrid(visited, cols, rows, dx, dy, hw, hh);
        return region;
    }

    private static double[] trimRayAgainstWalls(double ox, double oy, double ux, double uy,
                                                 double maxRay, List<double[]> walls) {
        double posT = maxRay;
        double negT = maxRay;
        double wallAnglePosDeg = 90.0;
        double wallAngleNegDeg = 90.0;

        for (double[] w : walls) {
            double wx1 = w[0], wy1 = w[1], wx2 = w[2], wy2 = w[3];
            double wdx = wx2 - wx1, wdy = wy2 - wy1;
            double wLen = Math.hypot(wdx, wdy);
            if (wLen < 1e-4) continue;

            double wux = wdx / wLen, wuy = wdy / wLen;
            double denom = ux * wdy - uy * wdx;
            if (Math.abs(denom) <= 1e-6) continue;

            double qpx = wx1 - ox, qpy = wy1 - oy;
            double tRay = (qpx * wdy - qpy * wdx) / denom;
            double uSeg = (qpx * uy - qpy * ux) / denom;
            if (uSeg >= -0.02 && uSeg <= 1.02) {
                double ang = Math.toDegrees(Math.acos(clamp(Math.abs(ux * wux + uy * wuy), 0.0, 1.0)));
                if (ang < 1.5) ang = 90.0;
                double faceOff = 0.0;
                if (w.length > 4 && w[4] > 0.0) {
                    faceOff = w[4] / Math.max(Math.sin(Math.toRadians(ang)), 0.2);
                }
                if (tRay > 0.05 && Math.max(0.0, tRay - faceOff) < posT) {
                    posT = Math.max(0.0, tRay - faceOff);
                    wallAnglePosDeg = ang;
                } else if (tRay < -0.05 && Math.max(0.0, -tRay - faceOff) < negT) {
                    negT = Math.max(0.0, -tRay - faceOff);
                    wallAngleNegDeg = ang;
                }
            }
        }
        return new double[]{posT, negT, wallAnglePosDeg, wallAngleNegDeg};
    }

    private static double[] findSeedInOpenSpace(double sMidX, double sMidY, double hw, double hh,
                                                List<double[]> walls, double halfBar) {
        double pad = Math.max(0.2, Math.min(halfBar * 0.5, Math.min(hw, hh) * 0.2));
        double cx = clamp(sMidX, -hw + pad, hw - pad);
        double cy = clamp(sMidY, -hh + pad, hh - pad);
        if (!hitsWallSegments(cx, cy, walls, pad)) {
            return new double[]{cx, cy};
        }

        double maxR = Math.hypot(hw, hh);
        for (double r = 0.25; r <= maxR; r += 0.25) {
            int steps = Math.max(12, (int) Math.ceil(2.0 * Math.PI * r / 0.25));
            for (int k = 0; k < steps; k++) {
                double a = (2.0 * Math.PI * k) / steps;
                double px = clamp(cx + Math.cos(a) * r, -hw + pad, hw - pad);
                double py = clamp(cy + Math.sin(a) * r, -hh + pad, hh - pad);
                if (!hitsWallSegments(px, py, walls, pad)) {
                    return new double[]{px, py};
                }
            }
        }
        return new double[]{cx, cy};
    }

    private static double[] computeExactConnectedNormalSpan(double seedX, double seedY,
                                                           double seedProj, double refAlong,
                                                           double hw, double hh,
                                                           double ux, double uy,
                                                           double nx, double ny,
                                                           List<double[]> walls, double halfBar) {
        CellRegion cell = buildConnectedCellRegion(seedX, seedY, hw, hh, walls, halfBar);
        return cell.projectBounds(nx, ny, halfBar);
    }

    private static double[] findBestAnchorAlongBar(double baseX, double baseY,
                                                   double ux, double uy,
                                                   double refX, double refY,
                                                   double hw, double hh,
                                                   List<double[]> walls, double pad) {
        return findConnectedPointAlongBar(baseX, baseY, ux, uy, refX, refY, hw, hh, walls, pad);
    }

    private static double[] computeBarIntervalAlongLine(double anchorX, double anchorY,
                                                        double ux, double uy,
                                                        double nx, double ny,
                                                        List<double[]> walls, double halfBar,
                                                        double hw, double hh) {
        double maxRay = Math.hypot(hw * 2.0, hh * 2.0);
        double[] leftRay = trimRayAgainstWalls(anchorX - nx * halfBar, anchorY - ny * halfBar, ux, uy, maxRay, walls);
        double[] centerRay = trimRayAgainstWalls(anchorX, anchorY, ux, uy, maxRay, walls);
        double[] rightRay = trimRayAgainstWalls(anchorX + nx * halfBar, anchorY + ny * halfBar, ux, uy, maxRay, walls);
        double posT = Math.min(leftRay[0], Math.min(centerRay[0], rightRay[0]));
        double negT = Math.min(leftRay[1], Math.min(centerRay[1], rightRay[1]));
        return new double[]{negT, posT, centerRay[3], centerRay[2]};
    }

    private static boolean isFreeExact(double px, double py, double hw, double hh, List<double[]> walls) {
        if (Math.abs(px) > hw + 1e-9 || Math.abs(py) > hh + 1e-9) return false;
        if (!insidePoly(px, py)) return false;
        for (double[] w : walls) {
            if (w.length <= 4) continue;
            double x1 = w[0], y1 = w[1], dx = w[2] - x1, dy = w[3] - y1;
            double lenSq = dx * dx + dy * dy;
            if (lenSq < 1e-6) continue;
            double t = Math.max(0.0, Math.min(1.0, ((px - x1) * dx + (py - y1) * dy) / lenSq));
            double ddx = px - (x1 + t * dx), ddy = py - (y1 + t * dy);
            if (ddx * ddx + ddy * ddy < (w[4] - 1e-6) * (w[4] - 1e-6)) return false;
        }
        return true;
    }

    private static double marchExact(double px, double py, double dx, double dy, double maxDist,
                                     double hw, double hh, List<double[]> walls) {
        double lo = 0.0, hi = 0.1;
        while (hi <= maxDist && isFreeExact(px + dx * hi, py + dy * hi, hw, hh, walls)) {
            lo = hi;
            hi += 0.1;
        }
        if (hi > maxDist) return lo;
        for (int i = 0; i < 10; i++) {
            double mid = 0.5 * (lo + hi);
            if (isFreeExact(px + dx * mid, py + dy * mid, hw, hh, walls)) lo = mid; else hi = mid;
        }
        return lo;
    }

    private static double climbExtreme(double sx, double sy, double sign, double nx, double ny,
                                       double hw, double hh, List<double[]> walls) {
        double[][] dirs = new double[9][];
        for (int k = 0; k < 8; k++) {
            double a = Math.toRadians(45.0 * k);
            dirs[k] = new double[]{Math.cos(a), Math.sin(a)};
        }
        dirs[8] = new double[]{sign * nx, sign * ny};
        double px = sx, py = sy;
        for (int it = 0; it < 10; it++) {
            boolean moved = false;
            for (double[] d : dirs) {
                if (sign * (nx * d[0] + ny * d[1]) <= 1e-6) continue;
                double t = marchExact(px, py, d[0], d[1], 4.0, hw, hh, walls);
                if (t > 1e-4) {
                    px += d[0] * t;
                    py += d[1] * t;
                    moved = true;
                }
            }
            if (!moved) break;
        }
        return nx * px + ny * py;
    }

    /** Luz de borde a borde: afina los extremos de la celda hasta tocar la cara real del material. */
    private static double[] exactEdgeSpan(CellRegion cell, double nx, double ny, double hw, double hh,
                                          List<double[]> walls, double effHalfBar) {
        double[] coarse = cell.projectBounds(nx, ny, effHalfBar);
        if (cell.openPoints.isEmpty()) return coarse;
        double[] lo = null, hi = null;
        double loP = Double.POSITIVE_INFINITY, hiP = Double.NEGATIVE_INFINITY;
        for (double[] pt : cell.openPoints) {
            double pr = nx * pt[0] + ny * pt[1];
            if (pr < loP) { loP = pr; lo = pt; }
            if (pr > hiP) { hiP = pr; hi = pt; }
        }
        double minP = climbExtreme(lo[0], lo[1], -1.0, nx, ny, hw, hh, walls);
        double maxP = climbExtreme(hi[0], hi[1], 1.0, nx, ny, hw, hh, walls);
        if (maxP - minP < effHalfBar * 2.0 || maxP - minP > (coarse[1] - coarse[0]) + 2.5) return coarse;
        return new double[]{minP, maxP};
    }

    private static boolean hitsWallSegments(double px, double py, List<double[]> walls, double pad) {
        if (walls == null || walls.isEmpty()) return false;
        double effPad = Math.max(0.15, pad);
        for (double[] w : walls) {
            double x1 = w[0], y1 = w[1], x2 = w[2], y2 = w[3];
            double dx = x2 - x1, dy = y2 - y1;
            double lenSq = dx * dx + dy * dy;
            if (lenSq < 1e-6) continue;
            double t = ((px - x1) * dx + (py - y1) * dy) / lenSq;
            t = Math.max(0.0, Math.min(1.0, t));
            double cx = x1 + t * dx;
            double cy = y1 + t * dy;
            double r = (w.length > 4) ? Math.max(effPad, w[4]) : effPad;
            double ddx = px - cx, ddy = py - cy;
            if (ddx * ddx + ddy * ddy < r * r) {
                return true;
            }
        }
        return false;
    }

    private static double clamp(double v, double min, double max) {
        if (min > max) return (min + max) / 2.0;
        return Math.max(min, Math.min(max, v));
    }

    private static double snapToNearest45(double deg) {
        double[] candidates = new double[]{-135.0, -90.0, -45.0, 0.0, 45.0, 90.0, 135.0, 180.0};
        double best = 0.0;
        double bestDiff = Double.MAX_VALUE;
        for (double cand : candidates) {
            double diff = Math.abs(normalizeDiffDeg(deg, cand));
            if (diff < bestDiff) {
                bestDiff = diff;
                best = cand;
            }
        }
        return best;
    }

    private static double normalizeDiffDeg(double a, double b) {
        double d = (a - b) % 360.0;
        if (d > 180.0) d -= 360.0;
        if (d < -180.0) d += 360.0;
        return d;
    }

    private static ProjectModel.CutPiece addPieceSpec(ProjectModel m, int strokeIdx, int memberIdx, double len, String desc,
                                                      double x1, double y1, double x2, double y2, boolean alt,
                                                      ProjectModel.MatSpec spec, boolean shortPost, boolean solera) {
        ProjectModel.CutPiece piece = newInterior(m, alt, len, desc, x1, y1, x2, y2);
        piece.spec = spec;
        piece.profileName = spec.profileName;
        piece.shortPost = shortPost;
        piece.solera = solera;
        piece.sourceStrokeIndex = strokeIdx;
        piece.generatedMemberIndex = memberIdx;
        m.innerSegments.add(piece);

        ProjectModel.CutPiece listPiece = newInterior(m, alt, len, desc, x1, y1, x2, y2);
        listPiece.spec = spec;
        listPiece.profileName = spec.profileName;
        listPiece.solera = solera;
        listPiece.sourceStrokeIndex = strokeIdx;
        listPiece.generatedMemberIndex = memberIdx;
        m.cutList.add(listPiece);
        return piece;
    }

    private static ProjectModel.CutPiece addPiece(ProjectModel m, int strokeIdx, int memberIdx, double len, String desc,
                                                double x1, double y1, double x2, double y2, boolean alt) {
        ProjectModel.CutPiece piece = newInterior(m, alt, len, desc, x1, y1, x2, y2);
        piece.sourceStrokeIndex = strokeIdx;
        piece.generatedMemberIndex = memberIdx;
        m.innerSegments.add(piece);

        ProjectModel.CutPiece listPiece = newInterior(m, alt, len, desc, x1, y1, x2, y2);
        listPiece.sourceStrokeIndex = strokeIdx;
        listPiece.generatedMemberIndex = memberIdx;
        m.cutList.add(listPiece);
        return piece;
    }

    private static double[] clipSegmentToBox(double x1, double y1, double x2, double y2,
                                            double xMin, double xMax, double yMin, double yMax) {
        if (xMin > xMax || yMin > yMax) return null;
        double t0 = 0.0, t1 = 1.0;
        double dx = x2 - x1;
        double dy = y2 - y1;
        double[] p = {-dx, dx, -dy, dy};
        double[] q = {x1 - xMin, xMax - x1, y1 - yMin, yMax - y1};

        for (int i = 0; i < 4; i++) {
            if (Math.abs(p[i]) < 1e-9) {
                if (q[i] < 0) return null;
            } else {
                double r = q[i] / p[i];
                if (p[i] < 0) {
                    if (r > t1) return null;
                    if (r > t0) t0 = r;
                } else {
                    if (r < t0) return null;
                    if (r < t1) t1 = r;
                }
            }
        }
        if (t0 > t1) return null;
        return new double[]{x1 + t0 * dx, y1 + t0 * dy, x1 + t1 * dx, y1 + t1 * dy};
    }

    /**
     * Piezas del marco rectangular con su contorno REAL: trapecios a 45 grados si el marco va a inglete,
     * o cabezales completos con laterales entre ellos si va a tope. Asi nunca quedan cuadrados ni encimados.
     */
    private static void addRectFrameSegments(ProjectModel m, double wOut, double hOut, double f,
                                             double cHw, double cHh, boolean door) {
        double hwIn = m.innerWidthCm / 2.0;
        double hhIn = m.innerHeightCm / 2.0;
        double hwOut = hwIn + f;
        double hhOut = hhIn + f;
        boolean square = !door && Math.abs(wOut - hOut) < 0.05;

        String descW;
        String descH;
        double lenW = wOut;
        double lenH = hOut;
        double[][] cBottom;
        double[][] cRight;
        double[][] cTop;
        double[][] cLeft;
        if (m.frameMitreCut) {
            descW = square ? "Ext. A/B: 45° tubo (45° tronz.)" : "Ext. A/B: 45° tubo (45° tronz.) [Ancho]";
            descH = square ? "Ext. A/B: 45° tubo (45° tronz.)" : "Ext. A/B: 45° tubo (45° tronz.) [Alto]";
            cBottom = new double[][]{{-hwOut, -hhOut}, {hwOut, -hhOut}, {hwIn, -hhIn}, {-hwIn, -hhIn}};
            cRight = new double[][]{{hwIn, -hhIn}, {hwOut, -hhOut}, {hwOut, hhOut}, {hwIn, hhIn}};
            cTop = new double[][]{{-hwIn, hhIn}, {hwIn, hhIn}, {hwOut, hhOut}, {-hwOut, hhOut}};
            cLeft = new double[][]{{-hwOut, -hhOut}, {-hwIn, -hhIn}, {-hwIn, hhIn}, {-hwOut, hhOut}};
            if (door) {
                descW = "Ext. A/B: 45° tubo (45° tronz.) [Superior]";
                descH = "Ext. Sup: 45° tubo (45° tronz.) | Ext. Inf: 90° tubo (0° tronz.) [Laterales]";
                lenH = hOut - f;
                cRight = new double[][]{{hwIn, -hhIn}, {hwOut, -hhIn}, {hwOut, hhOut}, {hwIn, hhIn}};
                cLeft = new double[][]{{-hwOut, -hhIn}, {-hwIn, -hhIn}, {-hwIn, hhIn}, {-hwOut, hhOut}};
            }
        } else {
            descW = door ? "Ext. A/B: 90° tubo (0° tronz.) [Cabezal]" : "Ext. A/B: 90° tubo (0° tronz.) [Cabezales]";
            descH = "Ext. A/B: 90° tubo (0° tronz.) [Laterales]";
            lenH = Math.max(1.0, hOut - 2.0 * f);
            cBottom = new double[][]{{-hwOut, -hhOut}, {hwOut, -hhOut}, {hwOut, -hhIn}, {-hwOut, -hhIn}};
            cRight = new double[][]{{hwIn, -hhIn}, {hwOut, -hhIn}, {hwOut, hhIn}, {hwIn, hhIn}};
            cTop = new double[][]{{-hwOut, hhIn}, {hwOut, hhIn}, {hwOut, hhOut}, {-hwOut, hhOut}};
            cLeft = new double[][]{{-hwOut, -hhIn}, {-hwIn, -hhIn}, {-hwIn, hhIn}, {-hwOut, hhIn}};
        }

        ProjectModel.CutPiece sBottom = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, lenW, descW, -cHw, -cHh, cHw, -cHh);
        ProjectModel.CutPiece sRight = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, lenH, descH, cHw, -cHh, cHw, cHh);
        ProjectModel.CutPiece sTop = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, lenW, descW, cHw, cHh, -cHw, cHh);
        ProjectModel.CutPiece sLeft = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, lenH, descH, -cHw, cHh, -cHw, -cHh);
        sBottom.contour2D = cBottom;
        sRight.contour2D = cRight;
        sTop.contour2D = cTop;
        sLeft.contour2D = cLeft;
        if (door) {
            // Sin pieza de abajo: los laterales bajan hasta el borde inferior del hueco (el piso).
            sRight.y1 = -hhIn;
            sLeft.y2 = -hhIn;
        } else {
            m.outerSegments.add(sBottom);
        }
        m.outerSegments.add(sRight);
        m.outerSegments.add(sTop);
        m.outerSegments.add(sLeft);
    }

    private static void buildRectangle(ProjectModel m, double wOut, double hOut, boolean door) {
        double hw = wOut / 2.0;
        double hh = hOut / 2.0;
        double f = m.frameFaceCm;

        double cHw = hw - f / 2.0;
        double cHh = hh - f / 2.0;
        addRectFrameSegments(m, wOut, hOut, f, cHw, cHh, door);

        if (door) {
            if (m.frameMitreCut) {
                m.cornerAngleSummary = "Puerta 3 lados | Esquinas superiores: 45° tubo (Tronzadora: 45°) | Base: 90° recto";
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, wOut,
                        "Ext. A/B: 45° tubo (45° tronz.) [Superior]", 0, 0, 0, 0));
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, hOut - f,
                        "Ext. Sup: 45° tubo (45° tronz.) | Ext. Inf: 90° tubo (0° tronz.) [Laterales]", 0, 0, 0, 0));
            } else {
                m.cornerAngleSummary = "Puerta 3 lados a tope | Tubo: 90° recto (Tronzadora: 0°)";
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, wOut,
                        "Ext. A/B: 90° tubo (0° tronz.) [Cabezal]", 0, 0, 0, 0));
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, Math.max(1.0, hOut - 2.0 * f),
                        "Ext. A/B: 90° tubo (0° tronz.) [Laterales]", 0, 0, 0, 0));
            }
        } else if (m.frameMitreCut) {
            m.cornerAngleSummary = "Marco 90° | Tubo: 45° ambos extremos (Tronzadora: 45°)";
            if (Math.abs(wOut - hOut) < 0.05) {
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 4, wOut,
                        "Ext. A/B: 45° tubo (45° tronz.)", 0, 0, 0, 0));
            } else {
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, wOut,
                        "Ext. A/B: 45° tubo (45° tronz.) [Ancho]", 0, 0, 0, 0));
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, hOut,
                        "Ext. A/B: 45° tubo (45° tronz.) [Alto]", 0, 0, 0, 0));
            }
        } else {
            m.cornerAngleSummary = "Marco 90° a tope | Tubo: 90° recto (Tronzadora: 0°)";
            double sideLen = Math.max(1.0, hOut - 2.0 * f);
            m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, wOut,
                    "Ext. A/B: 90° tubo (0° tronz.) [Cabezales]", 0, 0, 0, 0));
            m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, sideLen,
                    "Ext. A/B: 90° tubo (0° tronz.) [Laterales]", 0, 0, 0, 0));
        }

        m.clearSpacingCm = 0;
        m.centerToCenterSpacingCm = 0;
        m.spacingAdvisory = "Nota: 'tubo' = ángulo respecto al eje del perfil; 'tronz.' = escala de tronzadora.";

        // Con puertas el relleno va dentro de cada hoja (lo arma DoorLeaves), no en el hueco del marco principal.
        if (!door && DoorLeaves.on(m)) return;
        buildRectInfill(m);
    }

    /**
     * Relleno de la plantilla de un hueco rectangular de m.innerWidthCm x m.innerHeightCm centrado en (0, 0): el del
     * marco rectangular, o el de cada hoja de la puerta (DoorLeaves pone el tamaño de la hoja antes de llamarlo).
     */
    static void buildRectInfill(ProjectModel m) {
        if (m.infillType == ProjectModel.InfillType.CUSTOM_BRUSH || m.infillType == ProjectModel.InfillType.NONE) {
            return;
        }

        int count = Math.max(0, m.infillCount);
        double inW = m.innerWidthCm;
        double inH = m.innerHeightCm;
        double barW = m.infillFaceCm;
        boolean s2On = m.enableSecondDirection && m.secondCount > 0;

        if (m.infillType == ProjectModel.InfillType.CROSS_HV) {
            // Sentido 1 = verticales (piezas ENTERAS). Sentido 2 (si esta activo) = horizontales; si no, hay tantas
            // horizontales como verticales. Las horizontales se cortan en TRAMOS entre las verticales y el marco.
            int nV;
            int nH;
            if (m.enableSecondDirection) {
                nV = clampCount(m, false, count, inW, fitWidth(m, barW));
                nH = clampCount(m, true, Math.max(0, m.secondCount), inH, fitWidth(m, barW));
            } else {
                nV = clampCount(m, false, count, Math.min(inW, inH), fitWidth(m, barW));
                nH = nV;
            }
            if (nV == 1 && nH == 1) {
                ProjectModel.CutPiece vert = new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, inH,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, -inH / 2.0, 0, inH / 2.0);
                m.innerSegments.add(vert);
                m.cutList.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, inH,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, 0, 0, 0));
                List<ProjectModel.CutPiece> full = new ArrayList<>();
                full.add(vert);
                addSplitPieces(m, -inW / 2.0, 0, inW / 2.0, 0, full, barW / 2.0, 90.0, "Cruz Hor.");
                m.spacingAdvisory = "Cruz (+): 1 vertical entera y 1 horizontal en 2 tramos, con cortes a 90° (0° tronzadora).";
                return;
            }
            int s0 = m.innerSegments.size();
            double gapV = nV > 0 ? addRectBars(m, true, nV, inW, inH, barW,
                    "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]") : -1.0;
            List<ProjectModel.CutPiece> fullV = new ArrayList<>(m.innerSegments.subList(s0, m.innerSegments.size()));
            double gapH = nH > 0 ? addRectBarsSplit(m, false, nH, inW, inH, barW,
                    "Cruz Hor.", fullV) : -1.0;
            applyGridSpacing(m, nV, nH, gapV, gapH, barW);
            return;
        }

        if (m.infillType == ProjectModel.InfillType.CROSS_X && xGridWanted(m, count)) {
            addXGrid(m, inW, inH, barW, count);
            return;
        }
        if (m.infillType == ProjectModel.InfillType.CROSS_X) {
            double diag = Math.hypot(inW, inH);
            double angDeg = Math.toDegrees(Math.atan2(inH, inW));
            double cutEnd = 90.0 - angDeg / 2.0;
            double sawEnd = 90.0 - cutEnd;
            String desc = String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.) [Diagonal X]", cutEnd, sawEnd);
            // Una diagonal ENTERA y la otra en 2 tramos que llegan a sus caras.
            ProjectModel.CutPiece d1 = new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, diag, desc,
                    -inW / 2.0, -inH / 2.0, inW / 2.0, inH / 2.0);
            m.innerSegments.add(d1);
            m.cutList.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, diag, desc, 0, 0, 0, 0));
            List<ProjectModel.CutPiece> full = new ArrayList<>();
            full.add(d1);
            addSplitPieces(m, -inW / 2.0, inH / 2.0, inW / 2.0, -inH / 2.0, full, barW / 2.0, cutEnd, "Diagonal X");
            m.spacingAdvisory = "Equis (X): 1 diagonal entera y la otra en 2 tramos de esquina interior al centro.";
            return;
        }

        if (m.infillType == ProjectModel.InfillType.PIZZA_RADIAL) {
            int rays = Math.max(4, count);
            double hubR = hubRadius(m, barW);
            double[][] targets = new double[][]{
                    {-inW / 2.0, -inH / 2.0}, {inW / 2.0, -inH / 2.0},
                    {inW / 2.0, inH / 2.0}, {-inW / 2.0, inH / 2.0},
                    {0, -inH / 2.0}, {inW / 2.0, 0}, {0, inH / 2.0}, {-inW / 2.0, 0}
            };
            int useRays = Math.min(rays, targets.length);
            double wedgeAngle = 360.0 / useRays;
            double centerCut = wedgeAngle / 2.0;
            double centerSaw = 90.0 - centerCut;
            for (int i = 0; i < useRays; i++) {
                double tx = targets[i][0];
                double ty = targets[i][1];
                double dist = Math.hypot(tx, ty);
                double len = Math.max(2.0, dist - hubR);
                double ux = tx / dist;
                double uy = ty / dist;
                String cutsDesc = String.format(Locale.US,
                        "Centro: %.1f° tubo (%.1f° tronz.) | Borde: ajuste a tope", centerCut, centerSaw);
                m.innerSegments.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, len, cutsDesc,
                        ux * hubR, uy * hubR, tx, ty
                ));
                m.cutList.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, len, cutsDesc, 0, 0, 0, 0
                ));
            }
            m.spacingAdvisory = String.format(Locale.US,
                    "Radial (%d rayos): corte al centro a %.1f° tubo (%.1f° tronzadora).",
                    useRays, centerCut, centerSaw);
            return;
        }

        boolean s2Capable = m.infillType == ProjectModel.InfillType.VERTICAL
                || m.infillType == ProjectModel.InfillType.HORIZONTAL
                || m.infillType == ProjectModel.InfillType.DIAGONAL;
        if (count == 0 && !(s2On && s2Capable)) return;

        if (m.infillType == ProjectModel.InfillType.VERTICAL) {
            // Sentido 1 = verticales ENTERAS. Sentido 2 = horizontales en TRAMOS entre las verticales.
            count = clampCount(m, false, count, inW, fitWidth(m, barW));
            List<ProjectModel.CutPiece> full = new ArrayList<>();
            if (count > 0) {
                boolean[] altV = templatePlan(m, count);
                double[] wV = widthsOf(m, altV);
                double[] gapBox = new double[1];
                double[] centersV = uniformCenters(-inW / 2.0, inW, wV, gapBox);
                double gap = gapBox[0];
                m.clearSpacingCm = gap;
                m.centerToCenterSpacingCm = gap + barW;
                updateSpacingAdvisory(m, gap, inW, barW);

                int s0 = m.innerSegments.size();
                boolean[] shortV = shortPlan(m, count);
                for (int i = 0; i < count; i++) {
                    double cx = centersV[i];
                    // Plantilla intercalada: un tramo corto arriba y uno abajo.
                    if (shortV[i]) {
                        shortV[i] = addShortPair(m, cx, -inH / 2.0, cx, inH / 2.0, 90.0, 90.0, wV[i],
                                "Vertical", altV[i], null, 0.0);
                        if (shortV[i]) continue;
                    }
                    m.innerSegments.add(newInterior(m, altV[i], inH,
                            "Arr/Abj: 90° tubo (0° tronz.) [Vertical]",
                            cx, -inH / 2.0, cx, inH / 2.0
                    ));
                }
                addListRows(m, altV, shortV, inH, "Arr/Abj: 90° tubo (0° tronz.) [Verticales]");
                full.addAll(m.innerSegments.subList(s0, m.innerSegments.size()));
            }
            if (s2On) {
                int c2 = clampCount(m, true, m.secondCount, inH, fitWidth(m, barW));
                if (c2 > 0) {
                    m.clearSpacingSecondCm = addRectBarsSplit(m, false, c2, inW, inH, barW, "Horizontal", full);
                    appendSecondAdvisory(m);
                }
            }
        } else if (m.infillType == ProjectModel.InfillType.HORIZONTAL) {
            // Sentido 1 = horizontales ENTERAS. Sentido 2 = verticales en TRAMOS entre las horizontales.
            count = clampCount(m, false, count, inH, fitWidth(m, barW));
            List<ProjectModel.CutPiece> full = new ArrayList<>();
            if (count > 0) {
                boolean[] altH = templatePlan(m, count);
                double[] wH = widthsOf(m, altH);
                double[] gapBox = new double[1];
                double[] centersH = uniformCenters(-inH / 2.0, inH, wH, gapBox);
                double gap = gapBox[0];
                m.clearSpacingCm = gap;
                m.centerToCenterSpacingCm = gap + barW;
                updateSpacingAdvisory(m, gap, inH, barW);

                int s0 = m.innerSegments.size();
                boolean[] shortH = shortPlan(m, count);
                for (int i = 0; i < count; i++) {
                    double cy = centersH[i];
                    // Plantilla intercalada: un tramo corto a la izquierda y uno a la derecha.
                    if (shortH[i]) {
                        shortH[i] = addShortPair(m, -inW / 2.0, cy, inW / 2.0, cy, 90.0, 90.0, wH[i],
                                "Horizontal", altH[i], null, 0.0);
                        if (shortH[i]) continue;
                    }
                    m.innerSegments.add(newInterior(m, altH[i], inW,
                            "Izq/Der: 90° tubo (0° tronz.) [Horizontal]",
                            -inW / 2.0, cy, inW / 2.0, cy
                    ));
                }
                addListRows(m, altH, shortH, inW, "Izq/Der: 90° tubo (0° tronz.) [Horizontales]");
                full.addAll(m.innerSegments.subList(s0, m.innerSegments.size()));
            }
            if (s2On) {
                int c2 = clampCount(m, true, m.secondCount, inW, fitWidth(m, barW));
                if (c2 > 0) {
                    m.clearSpacingSecondCm = addRectBarsSplit(m, true, c2, inW, inH, barW, "Vertical", full);
                    appendSecondAdvisory(m);
                }
            }
        } else if (m.infillType == ProjectModel.InfillType.DIAGONAL) {
            double diagSpan = (inW + inH) / Math.sqrt(2.0);
            count = clampCountC(m, false, count, diagSpan, fitWidth(m, barW));
            int s0 = m.innerSegments.size();
            if (count > 0) addDiagonalDirection(m, inW, inH, barW, count, true, "Diag. /", null);
            List<ProjectModel.CutPiece> full = new ArrayList<>(m.innerSegments.subList(s0, m.innerSegments.size()));
            if (s2On) {
                int c2 = clampCountC(m, true, m.secondCount, diagSpan, fitWidth(m, barW));
                if (c2 > 0) addDiagonalDirection(m, inW, inH, barW, c2, false, "Diag. \\", full);
            }
        }
    }

    // ------------------------------------------------------------------
    // Limites de cantidad (que los barrotes no se encimen ni "engorden") y barrotes partidos en tramos
    // ------------------------------------------------------------------

    /** Cuantos barrotes caben en 'span' repartidos con luz libre >= 1 cm contra caras (luz a ambos lados). */
    private static int maxFitEdge(double span, double barW) {
        return Math.max(0, (int) Math.floor((span - MIN_CLEAR_GAP_CM) / (barW + MIN_CLEAR_GAP_CM)));
    }

    /** Igual, pero cuando el reparto es parejo centro a centro (diagonales y poligonos). */
    private static int maxFitCenter(double span, double barW) {
        return Math.max(0, (int) Math.floor((span - barW - MIN_CLEAR_GAP_CM) / (barW + MIN_CLEAR_GAP_CM)));
    }

    private static int clampCount(ProjectModel m, boolean second, int requested, double span, double barW) {
        return applyClamp(m, second, requested, maxFitEdge(span, barW));
    }

    private static int clampCountC(ProjectModel m, boolean second, int requested, double span, double barW) {
        return applyClamp(m, second, requested, maxFitCenter(span, barW));
    }

    private static int applyClamp(ProjectModel m, boolean second, int requested, int max) {
        if (requested <= max) return requested;
        m.countsClamped = true;
        if (second) m.secondCount = max;
        else m.infillCount = max;
        return max;
    }

    /** Alto del poligono (en la direccion perpendicular a las barras) al girarlo rotDeg grados. */
    private static double polyExtent(double[][] verts, double rotDeg) {
        double rad = Math.toRadians(rotDeg);
        double cosR = Math.cos(rad);
        double sinR = Math.sin(rad);
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (double[] v : verts) {
            double ry = -v[0] * sinR + v[1] * cosR;
            if (ry < minY) minY = ry;
            if (ry > maxY) maxY = ry;
        }
        return maxY - minY;
    }

    private static String angTxt(double a) {
        return (Math.abs(a - Math.rint(a)) < 0.05)
                ? String.format(Locale.US, "%d", (long) Math.rint(a))
                : String.format(Locale.US, "%.1f", a);
    }

    /**
     * Pone una barra de (x1,y1) a (x2,y2) pero CORTADA en tramos: cada vez que cruza una de las piezas enteras
     * ('against') se parte en la cara de esa pieza. Asi solo un grupo lleva piezas completas y el otro grupo son
     * tramos menores entre barrotes / marco. Cada tramo queda como pieza aparte (numeracion y lista de cortes).
     */
    private static void addSplitPieces(ProjectModel m, double x1, double y1, double x2, double y2,
                                       List<ProjectModel.CutPiece> against, double halfBar,
                                       double frameCutDeg, String tag) {
        addSplitPieces(m, x1, y1, x2, y2, against, halfBar, frameCutDeg, tag, false);
    }

    private static void addSplitPieces(ProjectModel m, double x1, double y1, double x2, double y2,
                                       List<ProjectModel.CutPiece> against, double halfBar,
                                       double frameCutDeg, String tag, boolean alt) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        if (len < 1.0) return;
        double ux = dx / len;
        double uy = dy / len;

        List<double[]> cuts = new ArrayList<>();
        if (against != null) {
            for (ProjectModel.CutPiece q : against) {
                double qdx = q.x2 - q.x1;
                double qdy = q.y2 - q.y1;
                double ql = Math.hypot(qdx, qdy);
                if (ql < 0.1) continue;
                double qux = qdx / ql;
                double quy = qdy / ql;
                double qnx = -quy;
                double qny = qux;
                double denom = qnx * ux + qny * uy;
                if (Math.abs(denom) < 0.05) continue;
                double tc = (qnx * (q.x1 - x1) + qny * (q.y1 - y1)) / denom;
                double hx = x1 + ux * tc;
                double hy = y1 + uy * tc;
                double sQ = (hx - q.x1) * qux + (hy - q.y1) * quy;
                double hq = (m.faceOf(q) > 0.0) ? m.faceOf(q) / 2.0 : halfBar;
                if (sQ < -hq - 0.5 || sQ > ql + hq + 0.5) continue;
                double w = hq / Math.abs(denom);
                // Solo las piezas que cruzan este tramo (los tramos cortos no llegan a todas).
                if (tc + w < 0.0 || tc - w > len) continue;
                double ang = Math.toDegrees(Math.acos(Math.min(1.0, Math.abs(qux * ux + quy * uy))));
                cuts.add(new double[]{tc - w, tc + w, ang});
            }
        }
        Collections.sort(cuts, (a, b) -> Double.compare(a[0], b[0]));

        int lid = 100000 + m.innerSegments.size();
        double cursor = 0.0;
        double startAng = frameCutDeg;
        for (double[] c : cuts) {
            if (c[1] <= cursor) continue;
            if (c[0] > cursor + 0.5) {
                emitSplit(m, x1, y1, ux, uy, cursor, c[0], startAng, c[2], tag, lid, alt);
            }
            cursor = c[1];
            startAng = c[2];
        }
        if (len - cursor > 0.5) {
            emitSplit(m, x1, y1, ux, uy, cursor, len, startAng, frameCutDeg, tag, lid, alt);
        }
    }

    private static void emitSplit(ProjectModel m, double x1, double y1, double ux, double uy,
                                  double a, double b, double angA, double angB, String tag, int lid, boolean alt) {
        double sx = x1 + ux * a;
        double sy = y1 + uy * a;
        double ex = x1 + ux * b;
        double ey = y1 + uy * b;
        double len = b - a;
        String desc;
        if (Math.abs(angA - angB) < 0.05) {
            desc = String.format(Locale.US, "Ext. A/B: %s° tubo (%s° tronz.) [%s]",
                    angTxt(angA), angTxt(Math.abs(90.0 - angA)), tag);
        } else {
            desc = String.format(Locale.US, "Ext. A: %s° tubo (%s° tronz.) | Ext. B: %s° tubo (%s° tronz.) [%s]",
                    angTxt(angA), angTxt(Math.abs(90.0 - angA)),
                    angTxt(angB), angTxt(Math.abs(90.0 - angB)), tag);
        }
        ProjectModel.CutPiece piece = newInterior(m, alt, len, desc, sx, sy, ex, ey);
        piece.lineId = lid;
        m.innerSegments.add(piece);
        addListRow(m, alt, 1, len, desc);
    }

    /** Igual que addRectBars (misma luz libre) pero cada barra va en tramos entre las piezas enteras 'against'. */
    private static double addRectBarsSplit(ProjectModel m, boolean vertical, int count, double inW, double inH,
                                           double barW, String tag, List<ProjectModel.CutPiece> against) {
        double span = vertical ? inW : inH;
        boolean[] altS = templatePlan(m, count);
        double[] gapBox = new double[1];
        double[] centersS = uniformCenters(-span / 2.0, span, widthsOf(m, altS), gapBox);
        boolean[] shortS = shortPlan(m, count);
        for (int i = 0; i < count; i++) {
            double c = centersS[i];
            if (shortS[i]) {
                boolean done = vertical
                        ? addShortPair(m, c, -inH / 2.0, c, inH / 2.0, 90.0, 90.0, barW, tag, altS[i], against, barW / 2.0)
                        : addShortPair(m, -inW / 2.0, c, inW / 2.0, c, 90.0, 90.0, barW, tag, altS[i], against, barW / 2.0);
                if (done) continue;
            }
            if (vertical) {
                addSplitPieces(m, c, -inH / 2.0, c, inH / 2.0, against, barW / 2.0, 90.0, tag, altS[i]);
            } else {
                addSplitPieces(m, -inW / 2.0, c, inW / 2.0, c, against, barW / 2.0, 90.0, tag, altS[i]);
            }
        }
        return gapBox[0];
    }

    /**
     * Barrotes paralelos repartidos con la misma luz libre entre si y contra el marco (misma formula
     * que Verticales / Horizontales). Devuelve la luz libre. vertical=true: barras verticales.
     */
    private static double addRectBars(ProjectModel m, boolean vertical, int count, double inW, double inH,
                                      double barW, String desc) {
        double span = vertical ? inW : inH;
        double len = vertical ? inH : inW;
        boolean[] altB = templatePlan(m, count);
        double[] gapBox = new double[1];
        double[] centersB = uniformCenters(-span / 2.0, span, widthsOf(m, altB), gapBox);
        boolean[] shortB = shortPlan(m, count);
        String tagB = vertical ? "Vertical" : "Horizontal";
        for (int i = 0; i < count; i++) {
            double c = centersB[i];
            if (shortB[i]) {
                shortB[i] = vertical
                        ? addShortPair(m, c, -inH / 2.0, c, inH / 2.0, 90.0, 90.0, barW, tagB, altB[i], null, 0.0)
                        : addShortPair(m, -inW / 2.0, c, inW / 2.0, c, 90.0, 90.0, barW, tagB, altB[i], null, 0.0);
                if (shortB[i]) continue;
            }
            if (vertical) {
                m.innerSegments.add(newInterior(m, altB[i], len, desc, c, -inH / 2.0, c, inH / 2.0));
            } else {
                m.innerSegments.add(newInterior(m, altB[i], len, desc, -inW / 2.0, c, inW / 2.0, c));
            }
        }
        addListRows(m, altB, shortB, len, desc);
        return gapBox[0];
    }

    private static void applyGridSpacing(ProjectModel m, int nV, int nH, double gapV, double gapH, double barW) {
        if (nV > 0 && nH > 0) {
            m.clearSpacingCm = gapV;
            m.centerToCenterSpacingCm = gapV + barW;
            m.clearSpacingSecondCm = gapH;
            m.spacingAdvisory = String.format(Locale.US,
                    "Cruz: %d vertical(es) y %d horizontal(es). Luz libre vert.: %s | hor.: %s.",
                    nV, nH,
                    LocalizationHelper.formatShortLength(gapV, m.unitSystem),
                    LocalizationHelper.formatShortLength(gapH, m.unitSystem));
        } else if (nV > 0) {
            m.clearSpacingCm = gapV;
            m.centerToCenterSpacingCm = gapV + barW;
            updateSpacingAdvisory(m, gapV, gapV * (nV + 1) + nV * barW, barW);
        } else if (nH > 0) {
            m.clearSpacingCm = gapH;
            m.centerToCenterSpacingCm = gapH + barW;
            updateSpacingAdvisory(m, gapH, gapH * (nH + 1) + nH * barW, barW);
        } else {
            m.spacingAdvisory = "Agrega barrotes a la cruz con Sentido 1 / Sentido 2.";
        }
    }

    private static void appendSecondAdvisory(ProjectModel m) {
        m.spacingAdvisory = m.spacingAdvisory + String.format(Locale.US, " | Sentido 2: luz libre %s.",
                LocalizationHelper.formatShortLength(m.clearSpacingSecondCm, m.unitSystem));
    }

    private static void addDiagonalDirection(ProjectModel m, double inW, double inH, double barW,
                                             int count, boolean positiveSlope, String tag,
                                             List<ProjectModel.CutPiece> against) {
        double diagSpan = (inW + inH) / Math.sqrt(2.0);
        double step = diagSpan / (count + 1);
        boolean[] altD = templatePlan(m, count);
        boolean mixed = anyAlt(altD);
        double[] centersD = null;
        if (mixed) {
            // Piezas de distinto ancho: luz libre pareja entre ellas.
            double[] gapBox = new double[1];
            centersD = uniformCenters(0.0, diagSpan, widthsOf(m, altD), gapBox);
            m.clearSpacingCm = Math.max(0.0, gapBox[0]);
            m.centerToCenterSpacingCm = m.clearSpacingCm + barW;
        } else {
            m.clearSpacingCm = Math.max(0.0, step - barW);
            m.centerToCenterSpacingCm = step;
        }
        updateSpacingAdvisory(m, m.clearSpacingCm, diagSpan, barW);

        double cMin = positiveSlope ? ((-inW / 2.0) + (-inH / 2.0)) : ((-inW / 2.0) - (inH / 2.0));
        double cMax = positiveSlope ? ((inW / 2.0) + (inH / 2.0)) : ((inW / 2.0) - (-inH / 2.0));
        double cStep = (cMax - cMin) / (count + 1);

        boolean[] shortD = shortPlan(m, count);
        for (int i = 1; i <= count; i++) {
            double c = mixed ? (cMin + centersD[i - 1] * Math.sqrt(2.0)) : (cMin + i * cStep);
            boolean altPiece = altD[i - 1];
            double[] seg = positiveSlope
                    ? clipLineXPlusYEqualsC(c, -inW / 2.0, inW / 2.0, -inH / 2.0, inH / 2.0)
                    : clipLineXMinusYEqualsC(c, -inW / 2.0, inW / 2.0, -inH / 2.0, inH / 2.0);
            if (seg != null) {
                double len = Math.hypot(seg[2] - seg[0], seg[3] - seg[1]);
                if (len > 1.0 && shortD[i - 1] && addShortPair(m, seg[0], seg[1], seg[2], seg[3], 45.0, 45.0,
                        altPiece ? m.altFaceCm : barW, tag, altPiece, against, barW / 2.0)) {
                    continue;
                }
                if (len > 1.0 && against != null) {
                    // Sentido 2: la diagonal va en tramos entre las diagonales enteras del Sentido 1.
                    addSplitPieces(m, seg[0], seg[1], seg[2], seg[3], against, barW / 2.0, 45.0, tag, altPiece);
                } else if (len > 1.0) {
                    String desc = "Ext. A/B: 45° tubo (45° tronz.) [" + tag + "]";
                    m.innerSegments.add(newInterior(m, altPiece, len, desc, seg[0], seg[1], seg[2], seg[3]));
                    addListRow(m, altPiece, 1, len, desc);
                }
            }
        }
    }

    /** Equis con mas de 1 pieza por sentido: cuadricula de diagonales (Sentido 1 enteras, Sentido 2 en tramos). */
    private static boolean xGridWanted(ProjectModel m, int count) {
        int nB = m.enableSecondDirection ? Math.max(0, m.secondCount) : count;
        return count > 1 || nB > 1;
    }

    private static void addXGrid(ProjectModel m, double inW, double inH, double barW, int count) {
        double diagSpan = (inW + inH) / Math.sqrt(2.0);
        boolean s2x = m.enableSecondDirection;
        int nA = clampCountC(m, false, count, diagSpan, fitWidth(m, barW));
        int nB = s2x ? clampCountC(m, true, Math.max(0, m.secondCount), diagSpan, fitWidth(m, barW)) : nA;
        int s0 = m.innerSegments.size();
        if (nA > 0) addDiagonalDirection(m, inW, inH, barW, nA, true, "Diag. /", null);
        List<ProjectModel.CutPiece> fullA = new ArrayList<>(m.innerSegments.subList(s0, m.innerSegments.size()));
        if (nB > 0) addDiagonalDirection(m, inW, inH, barW, nB, false, "Diag. \\", fullA);
    }

    private static void buildRegularPolygon(ProjectModel m, int n, double spanOut) {
        double apothemOut = spanOut / 2.0;
        double radiusOut = apothemOut / Math.cos(Math.PI / n);
        double sideOut = 2.0 * radiusOut * Math.sin(Math.PI / n);

        double f = m.frameFaceCm;
        double apothemCenter = Math.max(2.0, apothemOut - f / 2.0);
        double radiusCenter = apothemCenter / Math.cos(Math.PI / n);

        double interiorAngle = (n - 2) * 180.0 / n;
        double cutAngleFromPipe = interiorAngle / 2.0;
        double sawAngle = 90.0 - cutAngleFromPipe;
        final boolean circle = (m.shape == ProjectModel.ShapeType.CIRCLE);

        m.cornerAngleSummary = String.format(Locale.US,
                "Esquina %.1f° | Tubo: %.1f° (Tronzadora: %.1f°)",
                interiorAngle, cutAngleFromPipe, sawAngle);
        if (circle) {
            // Aro: una sola pieza curvada. Los barrotes llegan al aro con corte recto (ajustar a la curva).
            cutAngleFromPipe = 90.0;
            sawAngle = 0.0;
            m.cornerAngleSummary = String.format(Locale.US,
                    "Marco circular | Ø ext. %s | Ø eje del tubo %s",
                    LocalizationHelper.formatShortLength(spanOut, m.unitSystem),
                    LocalizationHelper.formatShortLength(Math.max(1.0, spanOut - f), m.unitSystem));
        }

        double startAngle = (n == 6) ? 0.0 : (Math.PI / n);
        double[][] verts = new double[n][2];
        for (int i = 0; i < n; i++) {
            double ang = startAngle + i * (2.0 * Math.PI / n);
            verts[i][0] = radiusCenter * Math.cos(ang);
            verts[i][1] = radiusCenter * Math.sin(ang);
        }
        double apothemInFrame = Math.max(2.0, apothemOut - f);
        double radiusInFrame = apothemInFrame / Math.cos(Math.PI / n);
        String polyDesc = circle ? "Aro curvado (rolar)"
                : String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.)", cutAngleFromPipe, sawAngle);
        for (int i = 0; i < n; i++) {
            int next = (i + 1) % n;
            ProjectModel.CutPiece seg = new ProjectModel.CutPiece(
                    "Marco", m.frameProfileName, 1, circle ? 0.0 : sideOut, polyDesc,
                    verts[i][0], verts[i][1], verts[next][0], verts[next][1]
            );
            double a0 = startAngle + i * (2.0 * Math.PI / n);
            double a1 = startAngle + next * (2.0 * Math.PI / n);
            seg.contour2D = new double[][]{
                    {radiusOut * Math.cos(a0), radiusOut * Math.sin(a0)},
                    {radiusOut * Math.cos(a1), radiusOut * Math.sin(a1)},
                    {radiusInFrame * Math.cos(a1), radiusInFrame * Math.sin(a1)},
                    {radiusInFrame * Math.cos(a0), radiusInFrame * Math.sin(a0)}
            };
            m.outerSegments.add(seg);
        }

        if (circle) {
            // Largo del aro medido por el eje del tubo: pi x (Ø exterior - ancho del tubo).
            double ringLen = Math.PI * Math.max(1.0, spanOut - f);
            m.cutList.add(new ProjectModel.CutPiece(
                    "Marco", m.frameProfileName, 1, ringLen,
                    String.format(Locale.US, "Aro curvado (rolar) Ø ext. %s | Ø eje %s | Radio de rolado (eje) %s | Corte recto 90° y soldar a tope",
                            LocalizationHelper.formatShortLength(spanOut, m.unitSystem),
                            LocalizationHelper.formatShortLength(Math.max(1.0, spanOut - f), m.unitSystem),
                            LocalizationHelper.formatShortLength(Math.max(0.5, (spanOut - f) / 2.0), m.unitSystem)),
                    0, 0, 0, 0
            ));
        } else {
            m.cutList.add(new ProjectModel.CutPiece(
                    "Marco", m.frameProfileName, n, sideOut,
                    String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.)", cutAngleFromPipe, sawAngle),
                    0, 0, 0, 0
            ));
        }

        if (m.infillType == ProjectModel.InfillType.CUSTOM_BRUSH || m.infillType == ProjectModel.InfillType.NONE) {
            return;
        }

        double apothemIn = Math.max(2.0, apothemOut - f);
        double radiusIn = apothemIn / Math.cos(Math.PI / n);
        double[][] inVerts = new double[n][2];
        for (int i = 0; i < n; i++) {
            double ang = startAngle + i * (2.0 * Math.PI / n);
            inVerts[i][0] = radiusIn * Math.cos(ang);
            inVerts[i][1] = radiusIn * Math.sin(ang);
        }

        int count = Math.max(0, m.infillCount);
        double barW = m.infillFaceCm;

        if (m.infillType == ProjectModel.InfillType.CROSS_HV) {
            int nV;
            int nH;
            double extV = polyExtent(inVerts, 90.0);
            double extH = polyExtent(inVerts, 0.0);
            if (m.enableSecondDirection) {
                nV = clampCountC(m, false, count, extV, fitWidth(m, barW));
                nH = clampCountC(m, true, Math.max(0, m.secondCount), extH, fitWidth(m, barW));
            } else {
                nV = clampCountC(m, false, count, Math.min(extV, extH), fitWidth(m, barW));
                nH = nV;
            }
            if (nV != 1 || nH != 1) {
                // Cuadricula: Sentido 1 = verticales ENTERAS, Sentido 2 = horizontales en TRAMOS.
                int s0 = m.innerSegments.size();
                double gapV = nV > 0 ? addPolygonBarsAtAngle(m, inVerts, 90.0, nV, barW, cutAngleFromPipe, sawAngle, null) : -1.0;
                List<ProjectModel.CutPiece> fullV = new ArrayList<>(m.innerSegments.subList(s0, m.innerSegments.size()));
                double gapH = nH > 0 ? addPolygonBarsAtAngle(m, inVerts, 0.0, nH, barW, cutAngleFromPipe, sawAngle, fullV) : -1.0;
                applyGridSpacing(m, nV, nH, gapV, gapH, barW);
                return;
            }
            double[][] vPoly = rotatePoly(inVerts, Math.toRadians(90.0));
            double[] yV = intersectPolygonHorizontal(vPoly, 0.0);
            List<ProjectModel.CutPiece> fullV = new ArrayList<>();
            if (yV != null) {
                double lenV = yV[1] - yV[0];
                ProjectModel.CutPiece vert = new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, lenV,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, yV[0], 0, yV[1]);
                m.innerSegments.add(vert);
                fullV.add(vert);
                m.cutList.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, lenV,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, 0, 0, 0));
            }
            double[] xH = intersectPolygonHorizontal(inVerts, 0.0);
            if (xH != null) {
                addSplitPieces(m, xH[0], 0, xH[1], 0, fullV, barW / 2.0, 90.0, "Cruz Hor.");
            }
            m.spacingAdvisory = "Cruz (+): 1 vertical entera y 1 horizontal en 2 tramos, con cortes a 90° (0° tronzadora).";
            return;
        }

        if (m.infillType == ProjectModel.InfillType.CROSS_X) {
            int rays = Math.max(4, count);
            double wedgeAngle = 360.0 / rays;
            double centerCut = wedgeAngle / 2.0;
            double centerSaw = 90.0 - centerCut;
            for (int i = 0; i < rays; i++) {
                double ang = i * (2.0 * Math.PI / rays);
                double tx = radiusIn * Math.cos(ang);
                double ty = radiusIn * Math.sin(ang);
                String desc = String.format(Locale.US,
                        "Centro: %.1f° tubo (%.1f° tronz.) | Borde: a tope", centerCut, centerSaw);
                m.innerSegments.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, radiusIn, desc, 0, 0, tx, ty
                ));
                m.cutList.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, radiusIn, desc, 0, 0, 0, 0
                ));
            }
            m.spacingAdvisory = String.format(Locale.US,
                    "Equis / Radios (%d tramos): centro a %.1f° tubo (%.1f° tronzadora).",
                    rays, centerCut, centerSaw);
            return;
        }

        if (m.infillType == ProjectModel.InfillType.PIZZA_RADIAL) {
            int rays = Math.max(3, count);
            double hubR = hubRadius(m, barW);
            double rayLen = Math.max(2.0, radiusIn - hubR);
            double wedgeAngle = 360.0 / rays;
            double centerCut = wedgeAngle / 2.0;
            double centerSaw = 90.0 - centerCut;
            double outerCut = cutAngleFromPipe;
            double outerSaw = 90.0 - outerCut;

            for (int i = 0; i < rays; i++) {
                double ang = startAngle + i * (2.0 * Math.PI / rays);
                double x1 = hubR * Math.cos(ang);
                double y1 = hubR * Math.sin(ang);
                double x2 = radiusIn * Math.cos(ang);
                double y2 = radiusIn * Math.sin(ang);
                String cutsDesc = String.format(Locale.US,
                        "Centro: %.1f° tubo (%.1f° tronz.) | Punta: %.1f° tubo (%.1f° tronz.)",
                        centerCut, centerSaw, outerCut, outerSaw);
                m.innerSegments.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, rayLen, cutsDesc, x1, y1, x2, y2
                ));
                m.cutList.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, rayLen, cutsDesc, 0, 0, 0, 0
                ));
            }
            m.clearSpacingCm = (hubR > 0) ? Math.max(0.0, (2.0 * Math.PI * hubR) / rays - barW) : 0.0;
            m.spacingAdvisory = String.format(Locale.US,
                    "Pizza (%d rayos): centro a %.1f° tubo (%.1f° tronz.) y punta a %.1f° tubo (%.1f° tronz.).",
                    rays, centerCut, centerSaw, outerCut, outerSaw);
            return;
        }

        boolean s2On = m.enableSecondDirection && m.secondCount > 0;
        boolean s2Capable = m.infillType == ProjectModel.InfillType.VERTICAL
                || m.infillType == ProjectModel.InfillType.HORIZONTAL
                || m.infillType == ProjectModel.InfillType.DIAGONAL;
        if (count == 0 && !(s2On && s2Capable)) {
            m.spacingAdvisory = "Agrega barrotes para calcular separación.";
            return;
        }

        double rotDeg = 0.0;
        double otherRot = 90.0;
        if (m.infillType == ProjectModel.InfillType.VERTICAL) {
            rotDeg = 90.0;
            otherRot = 0.0;
        } else if (m.infillType == ProjectModel.InfillType.DIAGONAL) {
            rotDeg = 45.0;
            otherRot = -45.0;
        }

        // Sentido 1 = piezas ENTERAS; Sentido 2 = tramos entre las piezas del Sentido 1.
        count = clampCountC(m, false, count, polyExtent(inVerts, rotDeg), fitWidth(m, barW));
        List<ProjectModel.CutPiece> full = new ArrayList<>();
        if (count > 0) {
            double span = apothemIn * 2.0;
            double freeTotal = span - sum(widthsOf(m, templatePlan(m, count)));
            double gap = freeTotal / (count + 1);
            m.clearSpacingCm = gap;
            m.centerToCenterSpacingCm = gap + barW;
            updateSpacingAdvisory(m, gap, span, barW);

            int s0 = m.innerSegments.size();
            addPolygonBarsAtAngle(m, inVerts, rotDeg, count, barW, cutAngleFromPipe, sawAngle, null);
            full.addAll(m.innerSegments.subList(s0, m.innerSegments.size()));
        }
        if (s2On && s2Capable) {
            int c2 = clampCountC(m, true, m.secondCount, polyExtent(inVerts, otherRot), fitWidth(m, barW));
            if (c2 > 0) {
                double g2 = addPolygonBarsAtAngle(m, inVerts, otherRot, c2, barW, cutAngleFromPipe, sawAngle, full);
                if (m.infillType != ProjectModel.InfillType.DIAGONAL) {
                    m.clearSpacingSecondCm = g2;
                    appendSecondAdvisory(m);
                }
            }
        }
    }

    private static double addPolygonBarsAtAngle(ProjectModel m, double[][] inVerts, double rotDeg,
                                              int count, double barW, double cutAngleFromPipe, double sawAngle,
                                              List<ProjectModel.CutPiece> against) {
        double rad = Math.toRadians(rotDeg);
        double cosR = Math.cos(rad);
        double sinR = Math.sin(rad);
        int n = inVerts.length;

        double[][] rotVerts = new double[n][2];
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            double rx = inVerts[i][0] * cosR + inVerts[i][1] * sinR;
            double ry = -inVerts[i][0] * sinR + inVerts[i][1] * cosR;
            rotVerts[i][0] = rx;
            rotVerts[i][1] = ry;
            if (ry < minY) minY = ry;
            if (ry > maxY) maxY = ry;
        }

        double stepY = (maxY - minY) / (count + 1);
        boolean[] altP = templatePlan(m, count);
        boolean[] shortP = shortPlan(m, count);
        boolean mixedP = anyAlt(altP);
        double[] centersP = null;
        double mixedGap = 0.0;
        if (mixedP) {
            // Piezas de distinto ancho: luz libre pareja entre ellas.
            double[] gapBox = new double[1];
            centersP = uniformCenters(0.0, maxY - minY, widthsOf(m, altP), gapBox);
            mixedGap = gapBox[0];
        }
        for (int i = 1; i <= count; i++) {
            double yLine = mixedP ? (minY + centersP[i - 1]) : (minY + i * stepY);
            boolean altPiece = altP[i - 1];
            double[] xRange = intersectPolygonHorizontal(rotVerts, yLine);
            if (xRange != null) {
                double len = xRange[1] - xRange[0];
                if (len > 1.0) {
                    double x1 = xRange[0] * cosR - yLine * sinR;
                    double y1 = xRange[0] * sinR + yLine * cosR;
                    double x2 = xRange[1] * cosR - yLine * sinR;
                    double y2 = xRange[1] * sinR + yLine * cosR;

                    double cutHere = (Math.abs(Math.abs(rotDeg) - 45.0) < 0.1) ? 45.0 : cutAngleFromPipe;
                    if (shortP[i - 1] && addShortPair(m, x1, y1, x2, y2, cutHere, cutHere,
                            altPiece ? m.altFaceCm : barW, against != null ? "Tramo" : "Polígono", altPiece,
                            against, barW / 2.0)) {
                        continue;
                    }
                    if (against != null) {
                        double frameCut = cutHere;
                        addSplitPieces(m, x1, y1, x2, y2, against, barW / 2.0, frameCut, "Tramo", altPiece);
                        continue;
                    }
                    String angleTag = (Math.abs(Math.abs(rotDeg) - 45.0) < 0.1)
                            ? "Ext. A/B: 45° tubo (45° tronz.) [Diagonal]"
                            : String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.)", cutAngleFromPipe, sawAngle);

                    m.innerSegments.add(newInterior(m, altPiece, len, angleTag, x1, y1, x2, y2));
                    addListRow(m, altPiece, 1, len, angleTag);
                }
            }
        }
        return mixedP ? Math.max(0.0, mixedGap) : Math.max(0.0, stepY - barW);
    }

    private static double[][] rotatePoly(double[][] poly, double rad) {
        double cosR = Math.cos(rad), sinR = Math.sin(rad);
        double[][] out = new double[poly.length][2];
        for (int i = 0; i < poly.length; i++) {
            out[i][0] = poly[i][0] * cosR + poly[i][1] * sinR;
            out[i][1] = -poly[i][0] * sinR + poly[i][1] * cosR;
        }
        return out;
    }

    private static void updateSpacingAdvisory(ProjectModel m, double gap, double totalSpan, double barW) {
        int maxRecommended = (int) Math.floor((totalSpan - 8.0) / (barW + 8.0));
        if (maxRecommended < 0) maxRecommended = 0;
        String gapStr = LocalizationHelper.formatShortLength(gap, m.unitSystem);
        String c2cStr = LocalizationHelper.formatShortLength(gap + barW, m.unitSystem);
        if (gap <= 0.5) {
            m.spacingAdvisory = String.format(Locale.US,
                    "Luz libre: %s. Sugerido: hasta %d perfiles.", gapStr, maxRecommended);
        } else if (gap < 8.0) {
            m.spacingAdvisory = String.format(Locale.US,
                    "Luz libre de %s (cerrada). Sugerido: hasta %d perfiles.", gapStr, maxRecommended);
        } else {
            m.spacingAdvisory = String.format(Locale.US,
                    "Luz libre entre barrotes: %s (centro a centro: %s).", gapStr, c2cStr);
        }
    }

    private static double[] clipLineXPlusYEqualsC(double c, double xMin, double xMax, double yMin, double yMax) {
        List<double[]> pts = new ArrayList<>();
        double y1 = c - xMin;
        if (y1 >= yMin - 1e-6 && y1 <= yMax + 1e-6) pts.add(new double[]{xMin, y1});
        double y2 = c - xMax;
        if (y2 >= yMin - 1e-6 && y2 <= yMax + 1e-6) pts.add(new double[]{xMax, y2});
        double x1 = c - yMin;
        if (x1 > xMin + 1e-6 && x1 < xMax - 1e-6) pts.add(new double[]{x1, yMin});
        double x2 = c - yMax;
        if (x2 > xMin + 1e-6 && x2 < xMax - 1e-6) pts.add(new double[]{x2, yMax});
        if (pts.size() < 2) return null;
        return new double[]{pts.get(0)[0], pts.get(0)[1], pts.get(1)[0], pts.get(1)[1]};
    }

    private static double[] clipLineXMinusYEqualsC(double c, double xMin, double xMax, double yMin, double yMax) {
        List<double[]> pts = new ArrayList<>();
        double y1 = xMin - c;
        if (y1 >= yMin - 1e-6 && y1 <= yMax + 1e-6) pts.add(new double[]{xMin, y1});
        double y2 = xMax - c;
        if (y2 >= yMin - 1e-6 && y2 <= yMax + 1e-6) pts.add(new double[]{xMax, y2});
        double x1 = c + yMin;
        if (x1 > xMin + 1e-6 && x1 < xMax - 1e-6) pts.add(new double[]{x1, yMin});
        double x2 = c + yMax;
        if (x2 > xMin + 1e-6 && x2 < xMax - 1e-6) pts.add(new double[]{x2, yMax});
        if (pts.size() < 2) return null;
        return new double[]{pts.get(0)[0], pts.get(0)[1], pts.get(1)[0], pts.get(1)[1]};
    }

    private static double[] intersectPolygonHorizontal(double[][] poly, double y) {
        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        int hits = 0;
        int n = poly.length;
        for (int i = 0; i < n; i++) {
            double x1 = poly[i][0], y1 = poly[i][1];
            double x2 = poly[(i + 1) % n][0], y2 = poly[(i + 1) % n][1];
            if ((y1 <= y && y2 > y) || (y2 <= y && y1 > y)) {
                double x = x1 + (y - y1) * (x2 - x1) / (y2 - y1);
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                hits++;
            }
        }
        if (hits < 2) return null;
        return new double[]{minX, maxX};
    }

    private static ProjectModel.StockResult optimizeStock(
            ProjectModel m, String roleTitle, String profileDesc, List<Double> pieces,
            double stockLenCm, double pricePerBar, double kerfCm, double minUsableScrapCm) {

        ProjectModel.StockResult res = new ProjectModel.StockResult();
        res.roleTitle = roleTitle;
        res.profileDesc = profileDesc;
        res.stockLengthCm = stockLenCm;

        List<Double> sorted = new ArrayList<>(pieces);
        Collections.sort(sorted, Collections.reverseOrder());

        List<Double> remainingPerBar = new ArrayList<>();
        List<StringBuilder> layouts = new ArrayList<>();

        for (double p : sorted) {
            res.totalUsedNetCm += p;
            double pieceWithKerf = p + kerfCm;
            if (p > stockLenCm) {
                int extraBars = (int) Math.ceil(p / stockLenCm);
                for (int k = 0; k < extraBars; k++) {
                    remainingPerBar.add(0.0);
                    layouts.add(new StringBuilder("Pieza larga " + LocalizationHelper.formatShortLength(p, m.unitSystem)));
                }
                continue;
            }
            int bestIdx = -1;
            double bestRem = Double.MAX_VALUE;
            for (int i = 0; i < remainingPerBar.size(); i++) {
                double rem = remainingPerBar.get(i);
                double need = (rem == stockLenCm) ? p : pieceWithKerf;
                if (rem >= need && (rem - need) < bestRem) {
                    bestRem = rem - need;
                    bestIdx = i;
                }
            }
            if (bestIdx == -1) {
                double remAfter = Math.max(0.0, stockLenCm - p);
                remainingPerBar.add(remAfter);
                layouts.add(new StringBuilder(LocalizationHelper.formatShortLength(p, m.unitSystem)));
            } else {
                double rem = remainingPerBar.get(bestIdx);
                double remAfter = Math.max(0.0, rem - pieceWithKerf);
                remainingPerBar.set(bestIdx, remAfter);
                layouts.get(bestIdx).append(" + ").append(LocalizationHelper.formatShortLength(p, m.unitSystem));
            }
        }

        res.stockBarsNeeded = remainingPerBar.size();
        // Sobrante: solo cuentan los pedazos de 1 m o mas, agrupados por largo ("6 tramos de 1.00 m").
        java.util.TreeMap<Long, Integer> leftByLen = new java.util.TreeMap<>(Collections.reverseOrder());
        for (int i = 0; i < remainingPerBar.size(); i++) {
            double rem = remainingPerBar.get(i);
            if (rem >= 100.0) {
                res.leftoverCm += rem;
                res.leftoverPieces++;
                long key = (long) Math.floor(rem + 1e-6);
                Integer cnt = leftByLen.get(key);
                leftByLen.put(key, cnt == null ? 1 : cnt + 1);
            }
            if (rem >= minUsableScrapCm) {
                res.usableScrapCm += rem;
            } else {
                res.wasteScrapCm += rem;
            }
            res.barLayouts.add(String.format(Locale.US,
                    "Tramo #%d: [%s] -> Sobrante: %s (%s)",
                    i + 1,
                    layouts.get(i).toString(),
                    LocalizationHelper.formatShortLength(rem, m.unitSystem),
                    rem >= minUsableScrapCm ? "Útil" : "Merma"
            ));
        }

        StringBuilder lt = new StringBuilder();
        for (java.util.Map.Entry<Long, Integer> en : leftByLen.entrySet()) {
            if (lt.length() > 0) lt.append(" + ");
            int q = en.getValue();
            lt.append(q).append(q == 1 ? " tramo de " : " tramos de ")
                    .append(LocalizationHelper.formatStockLength(en.getKey() / 100.0, m.unitSystem));
        }
        res.leftoverText = "Sobrante en total: " + (lt.length() > 0 ? lt.toString() : "ninguno de 1 m o más");

        res.purchaseCost = res.stockBarsNeeded * pricePerBar;
        double totalBoughtCm = res.stockBarsNeeded * stockLenCm;
        double costPerCm = (stockLenCm > 0) ? (pricePerBar / stockLenCm) : 0.0;
        res.netMaterialCost = (totalBoughtCm - res.usableScrapCm) * costPerCm;
        return res;
    }

    private static double[] computeConnectedSpanBounds(double seedX, double seedY,
                                                         double hw, double hh,
                                                         double ux, double uy,
                                                         double nx, double ny,
                                                         List<double[]> walls, double effHalfBar) {
        CellRegion cell = buildConnectedCellRegion(seedX, seedY, hw, hh, walls, effHalfBar);
        return cell.projectBounds(nx, ny, effHalfBar);
    }

    private static double[] findConnectedPointAlongBar(double baseX, double baseY,
                                                       double ux, double uy,
                                                       double seedX, double seedY,
                                                       double hw, double hh,
                                                       List<double[]> walls, double effHalfBar) {
        CellRegion cell = buildConnectedCellRegion(seedX, seedY, hw, hh, walls, effHalfBar);
        double nx = -uy;
        double ny = ux;
        double targetProj = nx * baseX + ny * baseY;
        return cell.findBestAnchorAtProj(targetProj, ux, uy, nx, ny, walls, effHalfBar);
    }

    // ------------------------------------------------------------------
    // Cubo / cajon: el pincel sobre una cara (puerta o paredes)
    // ------------------------------------------------------------------

    /**
     * Genera los grupos del pincel de una cara del cubo (0 = puerta, 1 = paredes) en un hueco de w x h cm. Los trazos del
     * cubo estan en fraccion del hueco: se estiran a esta cara. Los demas grupos quedan vacios para conservar su numero.
     * cap[0] = maximo de piezas que caben en el grupo activo (si es de esta cara).
     */
    static List<ProjectModel.CutPiece> cubePanelPieces(ProjectModel m, int face, double w, double h, int[] cap) {
        return cubePanelPieces(m, face, w, h, cap, -1);
    }

    /**
     * Igual, para una cara en particular del cubo (panel: 0 = puerta, 1 a 4 = paredes; -1 = sin cara): los postes que
     * se borraron solo en esa pared tampoco salen.
     */
    static List<ProjectModel.CutPiece> cubePanelPieces(ProjectModel m, int face, double w, double h, int[] cap,
                                                       int panel) {
        List<ProjectModel.CustomStroke> saved = new ArrayList<>(m.customStrokes);
        List<ProjectModel.CutPiece> savedSeg = new ArrayList<>(m.innerSegments);
        double savedGap = m.clearSpacingCm;
        String savedAdv = m.spacingAdvisory;
        int savedCap = m.maxAllowedCopiesForActiveStroke;
        // El pincel tambien deja renglones sueltos en la lista: en el cubo la lista se arma agrupada (CubeBox).
        int savedRows = m.cutList.size();
        List<ProjectModel.CutPiece> out = new ArrayList<>();
        try {
            m.customStrokes.clear();
            boolean any = false;
            for (ProjectModel.CustomStroke s : saved) {
                ProjectModel.CustomStroke t = new ProjectModel.CustomStroke();
                if (s.cubeFace == face) {
                    any = true;
                    t.spec = s.spec;
                    t.altSpec = s.altSpec;
                    t.solera = s.solera;
                    t.distAdjCm = s.distAdjCm;
                    t.copies = s.copies;
                    t.angleOffsetDeg = s.angleOffsetDeg;
                    t.skippedIndices.addAll(s.skippedIndices);
                    if (panel >= 1 && s.skippedPanels != null && !s.skippedPanels.isEmpty()) {
                        for (String tk : s.skippedPanels.split(";")) {
                            String[] pr = tk.trim().split(":");
                            if (pr.length != 2) continue;
                            try {
                                if (Integer.parseInt(pr[0].trim()) == panel) {
                                    int mem = Integer.parseInt(pr[1].trim());
                                    if (!t.skippedIndices.contains(mem)) t.skippedIndices.add(mem);
                                }
                            } catch (NumberFormatException ignored) {
                                // dato viejo: se ignora
                            }
                        }
                    }
                    t.postMode = s.postMode;
                    t.shortLenCm = s.shortLenCm;
                    t.altMaterial = s.altMaterial;
                    t.cubeFace = s.cubeFace;
                    for (double[] p : s.pointsCm) t.pointsCm.add(new double[]{p[0] * w, p[1] * h});
                }
                m.customStrokes.add(t);
            }
            if (!any) return out;
            m.innerSegments.clear();
            appendCustomStrokes(m, w, h);
            out.addAll(m.innerSegments);
            int act = m.activeStrokeIndex;
            if (cap != null && act >= 0 && act < saved.size() && saved.get(act).cubeFace == face) {
                cap[0] = Math.min(cap[0], m.maxAllowedCopiesForActiveStroke);
                savedGap = m.clearSpacingCm;
                savedAdv = m.spacingAdvisory;
            }
        } finally {
            m.customStrokes.clear();
            m.customStrokes.addAll(saved);
            m.innerSegments.clear();
            m.innerSegments.addAll(savedSeg);
            m.clearSpacingCm = savedGap;
            m.spacingAdvisory = savedAdv;
            m.maxAllowedCopiesForActiveStroke = savedCap;
            while (m.cutList.size() > savedRows) m.cutList.remove(m.cutList.size() - 1);
        }
        return out;
    }
}
