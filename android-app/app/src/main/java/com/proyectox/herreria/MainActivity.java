package com.proyectox.herreria;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private final ProjectModel model = new ProjectModel();
    private Workshop3DView workshop3DView;
    private TextView tvLiveBanner;
    private TextView tvBarCount;
    private TextView tvSecondCount;
    private TextView tvBrushStrokeLabel;
    private TextView tvStrokeCount;
    private TextView tvTiltAngle;
    private TextView tvResultsReport;
    private Button btnToggleBrush;
    private Button btnDeletePost;
    private Button btnPostMode, btnBrushAlt, btnShortMinus, btnShortPlus;
    private TextView tvShortLen;
    private LinearLayout llSoleraRow;
    private Button btnSoleraMinus, btnSoleraPlus;
    private TextView tvSoleraDist;
    private LinearLayout llAltBlock;
    private Spinner spAltTemplate, spAltMaterial, spAltProfile, spAltGauge;
    private EditText etAltPrice;
    /** Largo de cada tramo corto de las plantillas intercaladas. */
    private EditText etAltShortLen;
    /** true cuando la persona ya eligio a mano el material alterno (si no, se propone el tipo contrario). */
    private boolean altCustom = false;

    private Spinner spLanguage, spUnitSystem, spCurrency;
    private Spinner spShape, spFrameMaterial, spFrameProfile, spFrameGauge;
    private Spinner spInfillType, spInfillMaterial, spInfillProfile, spInfillGauge;
    private EditText etWidthCm, etHeightCm, etFrameGauge, etFrameStockLen, etFrameStockPrice;
    private EditText etCornerRadius;
    private EditText etInfillPrice, etHubDiameter, etKerfMm, etMinScrapCm, etConsumables, etLaborCost, etPaintCost;
    private CheckBox cbOuterMeasure, cbMitreCut, cbSecondDirection, cbShowCenterHub;

    private boolean syncingInputs = false;
    /** Posicion que se puso POR CODIGO en spInfillType; el aviso del Spinner llega despues y se ignora una vez. */
    private int silentInfillPos = -1;

    private ActivityResultLauncher<String> logoPicker;
    private ImageView dlgLogoPreview;
    private Bitmap pendingLogo;
    private boolean pendingLogoRemoved;

    /**
     * Tres listas encadenadas: tipo de material -> medida -> calibre (catalogo en MaterialCatalog).
     * Al cambiar el tipo se recarga la medida y al cambiar la medida se recarga el calibre
     * (intentando conservar el mismo calibre si existe en la nueva medida).
     */
    private final class MaterialPicker {
        final Spinner spType;
        final Spinner spSize;
        final Spinner spGauge;
        final EditText etFree;
        int typeIdx;
        int sizeIdx;
        int gaugeIdx;
        /** Categorias que ofrece esta lista (por defecto todo el catalogo). */
        List<MaterialCatalog.Category> cats = MaterialCatalog.CATEGORIES;

        /** Limita la lista a ciertas categorias (ej. solo angulos). */
        void useCats(List<MaterialCatalog.Category> c, int type, int size, int gauge) {
            cats = c;
            spType.setAdapter(new ArrayAdapter<>(MainActivity.this,
                    android.R.layout.simple_spinner_dropdown_item, cats));
            typeIdx = type;
            sizeIdx = size;
            gaugeIdx = gauge;
            spType.setSelection(typeIdx);
            bindSizes();
            bindGauges();
            updateFree();
        }
        /** Se avisa cuando la persona cambia una lista (no cuando se cambia por codigo). */
        Runnable onUserPick;
        /** Casilla "cara ancha al frente y atras" (solo se ve con perfiles rectangulares). */
        CheckBox cbWide;

        /**
         * Agrega la casilla de cara ancha debajo del calibre. Sin marcar: la cara angosta del perfil queda al frente y
         * atras (la ancha a los lados, de fondo). Marcada: la cara ancha queda al frente y atras.
         */
        void addWideBox(boolean checked) {
            if (cbWide != null || !(spGauge.getParent() instanceof LinearLayout)) return;
            LinearLayout parent = (LinearLayout) spGauge.getParent();
            cbWide = new CheckBox(MainActivity.this);
            cbWide.setText("Cara ancha al frente y atrás (caras angostas a los lados)");
            cbWide.setTextColor(android.graphics.Color.parseColor("#E2E8F0"));
            WhiteCheckDrawable.apply(cbWide);
            cbWide.setChecked(checked);
            cbWide.setOnCheckedChangeListener((b, c) -> {
                if (!syncingInputs) recalculateAll();
            });
            parent.addView(cbWide, parent.indexOfChild(spGauge) + 1, new LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            refreshWide();
        }

        /** La casilla solo aparece con perfil rectangular (en cuadrado, redondo, solera o angulo no cambia nada). */
        void refreshWide() {
            if (cbWide == null) return;
            MaterialCatalog.Size z = size();
            boolean rect = !z.round && !z.solera && !z.angle && Math.abs(z.sideAIn - z.sideBIn) > 1e-6;
            cbWide.setVisibility(rect && spGauge.getVisibility() == View.VISIBLE ? View.VISIBLE : View.GONE);
        }

        /** true = cara ancha al frente y atras. */
        boolean wide() {
            return cbWide != null && cbWide.isChecked();
        }

        /** Cambia la seleccion por codigo, sin disparar el recalculo de las listas. */
        void set(int type, int size, int gaugeFrom) {
            String prev = gauge().label;
            typeIdx = type;
            sizeIdx = size;
            spType.setSelection(typeIdx);
            bindSizes();
            gaugeIdx = MaterialCatalog.matchGauge(size(), prev);
            bindGauges();
            updateFree();
        }

        MaterialPicker(Spinner type, Spinner size, Spinner gauge, EditText free,
                       int typeIndex, int sizeIndex, int gaugeIndex) {
            spType = type;
            spSize = size;
            spGauge = gauge;
            etFree = free;
            typeIdx = typeIndex;
            sizeIdx = sizeIndex;
            gaugeIdx = gaugeIndex;

            spType.setAdapter(new ArrayAdapter<>(MainActivity.this,
                    android.R.layout.simple_spinner_dropdown_item, cats));
            spType.setSelection(typeIdx);
            bindSizes();
            bindGauges();
            updateFree();

            spType.setOnItemSelectedListener(new SimpleSelect() {
                @Override
                void picked(int pos) {
                    if (pos == typeIdx) return;
                    String prev = gauge().label;
                    typeIdx = pos;
                    sizeIdx = 0;
                    bindSizes();
                    gaugeIdx = MaterialCatalog.matchGauge(size(), prev);
                    bindGauges();
                    updateFree();
                    if (onUserPick != null) onUserPick.run();
                    recalculateAll();
                }
            });
            spSize.setOnItemSelectedListener(new SimpleSelect() {
                @Override
                void picked(int pos) {
                    if (pos == sizeIdx) return;
                    String prev = gauge().label;
                    sizeIdx = pos;
                    gaugeIdx = MaterialCatalog.matchGauge(size(), prev);
                    bindGauges();
                    if (onUserPick != null) onUserPick.run();
                    recalculateAll();
                }
            });
            spGauge.setOnItemSelectedListener(new SimpleSelect() {
                @Override
                void picked(int pos) {
                    if (pos == gaugeIdx) return;
                    gaugeIdx = pos;
                    if (onUserPick != null) onUserPick.run();
                    recalculateAll();
                }
            });
        }

        private void bindSizes() {
            spSize.setAdapter(new ArrayAdapter<>(MainActivity.this,
                    android.R.layout.simple_spinner_dropdown_item, category().sizes));
            spSize.setSelection(sizeIdx);
        }

        private void bindGauges() {
            spGauge.setAdapter(new ArrayAdapter<>(MainActivity.this,
                    android.R.layout.simple_spinner_dropdown_item, size().gauges));
            spGauge.setSelection(gaugeIdx);
            refreshWide();
        }

        private void updateFree() {
            if (etFree != null) etFree.setVisibility(category().legacy ? View.VISIBLE : View.GONE);
        }

        MaterialCatalog.Category category() {
            return cats.get(typeIdx);
        }

        MaterialCatalog.Size size() {
            List<MaterialCatalog.Size> l = category().sizes;
            return l.get(Math.max(0, Math.min(sizeIdx, l.size() - 1)));
        }

        MaterialCatalog.Gauge gauge() {
            List<MaterialCatalog.Gauge> l = size().gauges;
            return l.get(Math.max(0, Math.min(gaugeIdx, l.size() - 1)));
        }

        /** Calibre que se usa: el de la lista (o el texto libre en "Otros perfiles", si se escribio). */
        String gaugeText() {
            if (category().legacy && etFree != null) {
                String t = etFree.getText().toString().trim();
                if (!t.isEmpty()) return t;
            }
            return gauge().label;
        }
    }

    private abstract static class SimpleSelect implements AdapterView.OnItemSelectedListener {
        abstract void picked(int pos);

        @Override
        public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
            picked(position);
        }

        @Override
        public void onNothingSelected(AdapterView<?> parent) {
        }
    }

    private MaterialPicker framePicker;
    private MaterialPicker infillPicker;
    private MaterialPicker altPicker;
    /** Angulo del marco de los escalones (escalera helicoidal). */
    private MaterialPicker anglePicker;
    private View llBrushRow, llPostRow, llShortRow, llSizeRow, llMeasureRow, llPlateBlock, llHelicalBlock, tvAltLabel;
    private Spinner spPlateThick, spStairAngleType, spStairAngleSize, spStairAngleGauge;
    private EditText etHelRise, etHelTreadWide, etHelDiam, etHelPoleLen, etHelPolePrice, etHelPoleTop;
    /** Escaleras: altura de la escalera; escalera recta: inclinacion, ancho, zancas. */
    private EditText etStairHeight, etStairAngle, etStairWidth, etStringerPrice, etStairHPostLen, etStairTopTail;
    private View llStraightBlock;
    private Spinner spStringerWeb;
    private MaterialPicker stringerPicker;
    private boolean prevStraight = false;
    /** Escalera recta: lado de los postes de anclaje y del barandal. */
    private Spinner spStairAnchorSide, spStairFlights;
    private View llStairAnchorSide;
    /** Escalera recta: se toco el pasamanos (los botones de cantidad son del pasamanos). */
    private boolean stairRailPicked = false;
    /**
     * Escaleras: pieza que se toco en la vista (Workshop3DView.P_*) y su dato (peldaño, lado + 2 o grupo del pincel).
     * Se resalta y los botones de cantidad son de ella. 0 = nada elegido (lo de siempre).
     */
    private int pickSel = 0, pickSelAux = 0;
    private ProjectModel.InfillType lastStairInfill = null;
    /** Gestor de proyectos: proyecto activo. */
    private TextView tvActiveProject;
    /** true cuando ya se acepto el aviso de uso al abrir la app. */
    private boolean disclaimerOk = false;
    private TextView tvHelSteps;
    /** Escalera helicoidal: angulo invertido del marco y cara del extremo ancho (recta / curva). */
    private CheckBox cbHelInverted;
    private Spinner spHelFront;
    /** Boton pequeño de zoom de la vista 3D. */
    private Button btnZoom3D;
    private boolean prevHelical = false;
    private boolean prevCube = false;
    /** Cubo / cajon: fondo; secciones que se ocultan o cambian en esa plantilla. */
    private EditText etDepthCm;
    private View llInfillSection, llPostCountRow, llLockBlock;
    private TextView tvPostMatLabel, tvShortLabel;
    private Button btnStrokeMinus, btnStrokePlus, btnTiltMinus, btnTiltPlus;
    /** Cubo: solera alrededor de las patas y partes del interior que no se usan en el cubo. */
    private View llSkirtBlock, tvSense1Label, llSecondRow;
    private EditText etSkirtPrice;
    private MaterialPicker skirtPicker;
    /** Postes de anclaje del barandal / pasamanos: cantidad y material propio. */
    private View llPostBlock, llPostMat;
    private Button btnPostMinus, btnPostPlus;
    private TextView tvPostCount, tvPostInfo;
    private CheckBox cbPostOther;
    private Spinner spPostType, spPostSize, spPostGauge;
    private EditText etPostPrice;
    private MaterialPicker postPicker;
    /** Escalera helicoidal: postes de union entre escalones y pasamanos (solo se ven con esa plantilla). */
    private CheckBox cbHelLink, cbHelRail;
    private View llHelLinkMat, llHelRailBlock;
    private EditText etHelRailHeight, etHelLinkPrice, etHelPostPrice, etHelBarPrice, etHelHandPrice;
    private TextView tvHelBars, tvHelRailInfo;
    private MaterialPicker helLinkPicker, helPostPicker, helBarPicker, helHandPicker;
    /** Tipo de pasamanos (rolado / escalonado redondeado / escalonado a 45°) y postes intermedios. */
    private Spinner spHelHandStyle;
    private TextView tvHelMid;
    /** Material de los postes (se oculta con la esquina rolada: postes y pasamanos son una pieza) y su titulo. */
    private View llHelPostMat;
    private TextView tvHelHandMatLabel;
    /** Artefactos / aditamentos (bisagras y chapa): solo marco cuadrado / rectangular y de 3 lados. */
    private View llHardwareBlock;
    private Spinner spHingeType, spLockType;
    private TextView tvHingeCount, tvHingeMargin, tvLockHeight, tvHardwareInfo;
    private EditText etHingePrice, etLockPrice;
    /** Cubo: parrilla elevadiza con manivela (artefacto) y sus renglones. */
    private CheckBox cbGrill;
    private View llGrillBlock;
    private TextView tvGrillHeight, tvGrillBars, tvGrillPost, tvGrillInfo;
    /** Marco rectangular con puertas: cuantas y el material del marco de las hojas. */
    private Spinner spDoorCount;
    /** Cubo: altura de las patas (se escribe; los botones de 5 en 5 siguen igual). */
    private EditText etCubeLeg;
    private View llLegBlock;
    private MaterialPicker doorPicker;
    private EditText etDoorPrice;
    private View llDoorBlock, llDoorMat;
    /** Escaleras: puertas al inicio y / o arriba (por dentro de los pasamanos) y el relleno de su marco. */
    private CheckBox cbStairDoorBottom, cbStairDoorTop;
    private View llStairDoorOffer, llStairDoorMat;
    private MaterialPicker stairDoorInfPicker;
    private EditText etStairDoorInfPrice;
    private TextView tvStairDoorBars, tvStairDoorInfo;
    private TextView tvDoorInfo;
    /** Modo radial: pieza del centro (tubo redondo o aro de PTR rolado del catalogo). */
    private Spinner spHubPiece;
    private MaterialPicker hubPicker;
    private EditText etHubRingDiam, etHubPrice;
    private View llHubBlock, llHubMat;
    private TextView tvHubInfo;
    /** Tipo de pieza del centro que tiene la lista ahora (1 = tubo, 2 = PTR) y lo ultimo elegido de cada uno. */
    private int hubCatsKind = 0;
    private int[] hubTubeSel = null, hubPtrSel = null;

    /** Plantillas del interior: todas, o solo vertical / horizontal / cruz en la escalera helicoidal. */
    private static final ProjectModel.InfillType[] INFILL_ALL = {
            ProjectModel.InfillType.VERTICAL, ProjectModel.InfillType.HORIZONTAL, ProjectModel.InfillType.DIAGONAL,
            ProjectModel.InfillType.CROSS_HV, ProjectModel.InfillType.CROSS_X, ProjectModel.InfillType.PIZZA_RADIAL,
            ProjectModel.InfillType.CUSTOM_BRUSH, ProjectModel.InfillType.NONE};
    private static final ProjectModel.InfillType[] INFILL_HEL = {
            ProjectModel.InfillType.VERTICAL, ProjectModel.InfillType.HORIZONTAL, ProjectModel.InfillType.CROSS_HV};
    /** Escalera recta: se empieza sin relleno (el boton de inclinacion es el de la escalera) y luego se elige. */
    private static final ProjectModel.InfillType[] INFILL_STRAIGHT = {ProjectModel.InfillType.NONE,
            ProjectModel.InfillType.VERTICAL, ProjectModel.InfillType.HORIZONTAL, ProjectModel.InfillType.CROSS_HV};
    /** Al entrar a la escalera recta se pone "sin relleno". */
    private boolean straightStartNone = false;
    private ProjectModel.InfillType[] infillOpts = INFILL_ALL;

    /** Pintura de una seccion: color, litros y precio por litro. */
    private static final class PaintRow {
        Spinner sp;
        EditText liters;
        EditText price;
        View inputs;
        int last = 0;
    }

    /** Secciones con pintura (mismo orden que PaintColors.SECTIONS). */
    private final PaintRow[] paintRows = new PaintRow[7];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        installCrashLog();

        logoPicker = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri == null) return;
            Bitmap b = CompanyProfile.decodeScaled(this, uri, 600);
            if (b == null) {
                Toast.makeText(this, "No se pudo leer esa imagen", Toast.LENGTH_SHORT).show();
                return;
            }
            pendingLogo = b;
            pendingLogoRemoved = false;
            if (dlgLogoPreview != null) dlgLogoPreview.setImageBitmap(b);
        });

        workshop3DView = findViewById(R.id.workshop3DView);
        tvLiveBanner = findViewById(R.id.tvLiveBanner);
        tvBarCount = findViewById(R.id.tvBarCount);
        tvSecondCount = findViewById(R.id.tvSecondCount);
        tvBrushStrokeLabel = findViewById(R.id.tvBrushStrokeLabel);
        tvStrokeCount = findViewById(R.id.tvStrokeCount);
        tvTiltAngle = findViewById(R.id.tvTiltAngle);
        tvResultsReport = findViewById(R.id.tvResultsReport);
        btnToggleBrush = findViewById(R.id.btnToggleBrush);
        btnDeletePost = findViewById(R.id.btnDeletePost);
        btnPostMode = findViewById(R.id.btnPostMode);
        btnBrushAlt = findViewById(R.id.btnBrushAlt);
        btnShortMinus = findViewById(R.id.btnShortMinus);
        btnShortPlus = findViewById(R.id.btnShortPlus);
        tvShortLen = findViewById(R.id.tvShortLen);
        llSoleraRow = findViewById(R.id.llSoleraRow);
        btnSoleraMinus = findViewById(R.id.btnSoleraMinus);
        btnSoleraPlus = findViewById(R.id.btnSoleraPlus);
        tvSoleraDist = findViewById(R.id.tvSoleraDist);
        llAltBlock = findViewById(R.id.llAltBlock);
        spAltTemplate = findViewById(R.id.spAltTemplate);
        spAltMaterial = findViewById(R.id.spAltMaterial);
        spAltProfile = findViewById(R.id.spAltProfile);
        spAltGauge = findViewById(R.id.spAltGauge);
        etAltPrice = findViewById(R.id.etAltPrice);
        etAltShortLen = findViewById(R.id.etAltShortLen);

        spLanguage = findViewById(R.id.spLanguage);
        spUnitSystem = findViewById(R.id.spUnitSystem);
        spCurrency = findViewById(R.id.spCurrency);

        spShape = findViewById(R.id.spShape);
        spFrameMaterial = findViewById(R.id.spFrameMaterial);
        spFrameProfile = findViewById(R.id.spFrameProfile);
        spFrameGauge = findViewById(R.id.spFrameGauge);
        spInfillType = findViewById(R.id.spInfillType);
        spInfillMaterial = findViewById(R.id.spInfillMaterial);
        spInfillProfile = findViewById(R.id.spInfillProfile);
        spInfillGauge = findViewById(R.id.spInfillGauge);

        etWidthCm = findViewById(R.id.etWidthCm);
        etHeightCm = findViewById(R.id.etHeightCm);
        etCornerRadius = findViewById(R.id.etCornerRadius);
        etFrameGauge = findViewById(R.id.etFrameGauge);
        etFrameStockLen = findViewById(R.id.etFrameStockLen);
        etFrameStockPrice = findViewById(R.id.etFrameStockPrice);

        etInfillPrice = findViewById(R.id.etInfillPrice);
        etHubDiameter = findViewById(R.id.etHubDiameter);
        etKerfMm = findViewById(R.id.etKerfMm);
        etMinScrapCm = findViewById(R.id.etMinScrapCm);
        etConsumables = findViewById(R.id.etConsumables);
        etLaborCost = findViewById(R.id.etLaborCost);
        etPaintCost = findViewById(R.id.etPaintCost);

        cbOuterMeasure = findViewById(R.id.cbOuterMeasure);
        cbMitreCut = findViewById(R.id.cbMitreCut);
        cbSecondDirection = findViewById(R.id.cbSecondDirection);
        cbShowCenterHub = findViewById(R.id.cbShowCenterHub);

        llBrushRow = findViewById(R.id.llBrushRow);
        llPostRow = findViewById(R.id.llPostRow);
        llShortRow = findViewById(R.id.llShortRow);
        llSizeRow = findViewById(R.id.llSizeRow);
        llMeasureRow = findViewById(R.id.llMeasureRow);
        llPlateBlock = findViewById(R.id.llPlateBlock);
        llHelicalBlock = findViewById(R.id.llHelicalBlock);
        llPostBlock = findViewById(R.id.llPostBlock);
        llPostMat = findViewById(R.id.llPostMat);
        btnPostMinus = findViewById(R.id.btnPostMinus);
        btnPostPlus = findViewById(R.id.btnPostPlus);
        tvPostCount = findViewById(R.id.tvPostCount);
        tvPostInfo = findViewById(R.id.tvPostInfo);
        cbPostOther = findViewById(R.id.cbPostOther);
        spPostType = findViewById(R.id.spPostType);
        spPostSize = findViewById(R.id.spPostSize);
        spPostGauge = findViewById(R.id.spPostGauge);
        etPostPrice = findViewById(R.id.etPostPrice);
        etDepthCm = findViewById(R.id.etDepthCm);
        llInfillSection = findViewById(R.id.llInfillSection);
        llPostCountRow = findViewById(R.id.llPostCountRow);
        llLockBlock = findViewById(R.id.llLockBlock);
        tvPostMatLabel = findViewById(R.id.tvPostMatLabel);
        tvShortLabel = findViewById(R.id.tvShortLabel);
        btnStrokeMinus = findViewById(R.id.btnStrokeMinus);
        btnStrokePlus = findViewById(R.id.btnStrokePlus);
        btnTiltMinus = findViewById(R.id.btnTiltMinus);
        btnTiltPlus = findViewById(R.id.btnTiltPlus);
        llSkirtBlock = findViewById(R.id.llSkirtBlock);
        etCubeLeg = findViewById(R.id.etCubeLeg);
        llLegBlock = findViewById(R.id.llLegBlock);
        tvSense1Label = findViewById(R.id.tvSense1Label);
        llSecondRow = findViewById(R.id.llSecondRow);
        etSkirtPrice = findViewById(R.id.etSkirtPrice);
        tvAltLabel = findViewById(R.id.tvAltLabel);
        spPlateThick = findViewById(R.id.spPlateThick);
        spStairAngleType = findViewById(R.id.spStairAngleType);
        spStairAngleSize = findViewById(R.id.spStairAngleSize);
        spStairAngleGauge = findViewById(R.id.spStairAngleGauge);
        etHelRise = findViewById(R.id.etHelRise);
        etHelTreadWide = findViewById(R.id.etHelTreadWide);
        etHelDiam = findViewById(R.id.etHelDiam);
        etHelPoleLen = findViewById(R.id.etHelPoleLen);
        etHelPolePrice = findViewById(R.id.etHelPolePrice);
        etHelPoleTop = findViewById(R.id.etHelPoleTop);
        etStairHeight = findViewById(R.id.etStairHeight);
        etStairAngle = findViewById(R.id.etStairAngle);
        etStairWidth = findViewById(R.id.etStairWidth);
        etStairHPostLen = findViewById(R.id.etStairHPostLen);
        etStairTopTail = findViewById(R.id.etStairTopTail);
        etStringerPrice = findViewById(R.id.etStringerPrice);
        llStraightBlock = findViewById(R.id.llStraightBlock);
        spStringerWeb = findViewById(R.id.spStringerWeb);
        spStairAnchorSide = findViewById(R.id.spStairAnchorSide);
        spStairFlights = findViewById(R.id.spStairFlights);
        llStairAnchorSide = findViewById(R.id.llStairAnchorSide);
        tvHelSteps = findViewById(R.id.tvHelSteps);
        cbHelInverted = findViewById(R.id.cbHelInverted);
        spHelFront = findViewById(R.id.spHelFront);
        btnZoom3D = findViewById(R.id.btnZoom3D);
        tvActiveProject = findViewById(R.id.tvActiveProject);
        cbHelLink = findViewById(R.id.cbHelLink);
        cbHelRail = findViewById(R.id.cbHelRail);
        llHelLinkMat = findViewById(R.id.llHelLinkMat);
        llHelRailBlock = findViewById(R.id.llHelRailBlock);
        etHelRailHeight = findViewById(R.id.etHelRailHeight);
        etHelLinkPrice = findViewById(R.id.etHelLinkPrice);
        etHelPostPrice = findViewById(R.id.etHelPostPrice);
        etHelBarPrice = findViewById(R.id.etHelBarPrice);
        etHelHandPrice = findViewById(R.id.etHelHandPrice);
        tvHelBars = findViewById(R.id.tvHelBars);
        tvHelRailInfo = findViewById(R.id.tvHelRailInfo);
        llHardwareBlock = findViewById(R.id.llHardwareBlock);
        spHingeType = findViewById(R.id.spHingeType);
        spLockType = findViewById(R.id.spLockType);
        tvHingeCount = findViewById(R.id.tvHingeCount);
        tvHingeMargin = findViewById(R.id.tvHingeMargin);
        tvLockHeight = findViewById(R.id.tvLockHeight);
        tvHardwareInfo = findViewById(R.id.tvHardwareInfo);
        etHingePrice = findViewById(R.id.etHingePrice);
        etLockPrice = findViewById(R.id.etLockPrice);
        spHelHandStyle = findViewById(R.id.spHelHandStyle);
        tvHelMid = findViewById(R.id.tvHelMid);
        llHelPostMat = findViewById(R.id.llHelPostMat);
        tvHelHandMatLabel = findViewById(R.id.tvHelHandMatLabel);
        cbGrill = findViewById(R.id.cbGrill);
        llGrillBlock = findViewById(R.id.llGrillBlock);
        tvGrillHeight = findViewById(R.id.tvGrillHeight);
        tvGrillBars = findViewById(R.id.tvGrillBars);
        tvGrillPost = findViewById(R.id.tvGrillPost);
        tvGrillInfo = findViewById(R.id.tvGrillInfo);
        spDoorCount = findViewById(R.id.spDoorCount);
        etDoorPrice = findViewById(R.id.etDoorPrice);
        llDoorBlock = findViewById(R.id.llDoorBlock);
        cbStairDoorBottom = findViewById(R.id.cbStairDoorBottom);
        cbStairDoorTop = findViewById(R.id.cbStairDoorTop);
        llStairDoorOffer = findViewById(R.id.llStairDoorOffer);
        llStairDoorMat = findViewById(R.id.llStairDoorMat);
        etStairDoorInfPrice = findViewById(R.id.etStairDoorInfPrice);
        tvStairDoorBars = findViewById(R.id.tvStairDoorBars);
        tvStairDoorInfo = findViewById(R.id.tvStairDoorInfo);
        llDoorMat = findViewById(R.id.llDoorMat);
        tvDoorInfo = findViewById(R.id.tvDoorInfo);
        spHubPiece = findViewById(R.id.spHubPiece);
        etHubRingDiam = findViewById(R.id.etHubRingDiam);
        etHubPrice = findViewById(R.id.etHubPrice);
        llHubBlock = findViewById(R.id.llHubBlock);
        llHubMat = findViewById(R.id.llHubMat);
        tvHubInfo = findViewById(R.id.tvHubInfo);

        setupLocaleAndUnitsSpinners();
        setupSpinners();
        addFieldLabels();
        setupLiveTextWatchers();
        setupButtons();
        setupPaintRows();
        whiteInputs(findViewById(android.R.id.content));
        recalculateAll();
        refreshActiveProject();
        disclaimerOk = savedInstanceState != null && savedInstanceState.getBoolean("aviso_ok", false);
        if (!disclaimerOk) showDisclaimer();
    }

    private ProjectModel.CustomStroke activeStroke() {
        if (model.customStrokes.isEmpty()) return null;
        int idx = (model.activeStrokeIndex >= 0 && model.activeStrokeIndex < model.customStrokes.size())
                ? model.activeStrokeIndex : model.customStrokes.size() - 1;
        return model.customStrokes.get(idx);
    }

    private void syncStrokeControls() {
        // Pieza elegida (no escalera) que ya no existe (se limpio o se borro el grupo): se suelta.
        if (pickSel >= Workshop3DView.G_FRAME && !model.shape.isStepStair()) {
            int n = model.customStrokes.size();
            if ((pickSel == Workshop3DView.G_STROKE && pickSelAux >= n)
                    || (pickSel == Workshop3DView.G_ANCHOR && pickSelAux > 0 && pickSelAux - 1 >= n)) {
                clearPick();
            } else if (pickSel == Workshop3DView.G_STROKE) {
                model.activeStrokeIndex = pickSelAux;
            } else if (pickSel == Workshop3DView.G_ANCHOR && pickSelAux > 0) {
                model.activeStrokeIndex = pickSelAux - 1;
            }
        }
        ProjectModel.CustomStroke s = activeStroke();
        if (s == null) {
            tvBrushStrokeLabel.setText("Grupo:");
            tvStrokeCount.setText("1");
            tvTiltAngle.setText(String.format(Locale.US, "%+.0f°", model.brushTiltAdjustDeg));
        } else {
            int idx = model.customStrokes.indexOf(s) + 1;
            tvBrushStrokeLabel.setText("Grupo #" + idx + ":");
            tvStrokeCount.setText(String.valueOf(Math.max(1, s.copies)));
            tvTiltAngle.setText(String.format(Locale.US, "%+.0f°", s.angleOffsetDeg));
        }
        // Pasamanos de escalera: el boton de inclinacion mueve el marco (25° a 45°) hasta que se empiezan a dibujar
        // postes; desde ahi mueve los postes en turno.
        if (stairFrameTiltTurn()) {
            tvTiltAngle.setText(String.format(Locale.US, "%.0f°", model.stairTiltDeg));
        }
        // Plantilla intercalada (sin grupos dibujados con pincel): "Grupo" mueve la cantidad de barrotes y
        // "Tamaño poste corto" el largo de los tramos cortos, de cm en cm.
        boolean tpl = templateTurn();
        if (tpl) {
            tvBrushStrokeLabel.setText("Barrotes de la plantilla:");
            tvStrokeCount.setText(String.valueOf(model.infillCount));
        }
        // Cubo: mientras no se dibuje nada, el boton de inclinacion es el tamaño de la puerta.
        boolean cube = model.shape.isCube();
        boolean doorTurn = doorTurnNow();
        if (skirtTurn()) {
            int idx = model.customStrokes.indexOf(s) + 1;
            tvBrushStrokeLabel.setText("Soleras de las patas (grupo #" + idx + "):");
        }
        btnTiltMinus.setText(doorTurn ? "-" : "-5°");
        btnTiltPlus.setText(doorTurn ? "+" : "+5°");
        if (doorTurn) {
            tvBrushStrokeLabel.setText("Tamaño de la puerta:");
            tvTiltAngle.setText(String.format(Locale.US, "%d%%", Math.max(CubeBox.PCT_MIN,
                    Math.min(CubeBox.PCT_MAX, model.cubeDoorPct))));
        }
        if (model.shape.isStepStair()) {
            // Escaleras de peldaños: cantidad e inclinacion actuan sobre los barrotes de los peldaños.
            String tn = model.infillType == ProjectModel.InfillType.HORIZONTAL ? "horizontales"
                    : (model.infillType == ProjectModel.InfillType.CROSS_HV ? "cruz" : "verticales");
            tvBrushStrokeLabel.setText("Barrotes del peldaño (" + tn + "):");
            tvStrokeCount.setText(String.valueOf(model.infillCount));
            tvTiltAngle.setText(String.format(Locale.US, "%+.0f°", model.helBarTiltDeg));
            if (pickTurn() && pickLabel() != null) {
                tvBrushStrokeLabel.setText(pickLabel());
                tvStrokeCount.setText(pickCountText());
            }
            if (railTurn()) {
                tvBrushStrokeLabel.setText(straightAngleTurn() ? "Pasamanos (máx. 2) | inclinación:"
                        : "Pasamanos (uno de cada lado = 2):");
                tvStrokeCount.setText(String.valueOf(stairRailCount()));
                if (straightAngleTurn()) {
                    btnTiltMinus.setText("-1°");
                    btnTiltPlus.setText("+1°");
                    tvTiltAngle.setText(String.format(Locale.US, "%.0f°", model.stairAngleDeg));
                }
            } else if (stairPostTurn()) {
                ProjectModel.CustomStroke vs = activeStroke();
                boolean hz = vs.cubeFace == StraightStair.STROKE_HPOST;
                boolean cen = model.straightData != null && model.straightData.central();
                tvBrushStrokeLabel.setText((hz ? "Postes horizontales a la pared" : "Postes verticales al piso")
                        + (cen && !hz ? ":" : " (lado " + StraightStair.sideName(vs.stairSide < 0 ? -1 : 1) + "):"));
                tvStrokeCount.setText(String.valueOf(vs.copies));
            } else if (straightAngleTurn()) {
                // Escalera recta sin relleno todavia: el boton de inclinacion es el de la escalera (17° a 45°).
                tvBrushStrokeLabel.setText("Inclinación de la escalera:");
                btnTiltMinus.setText("-1°");
                btnTiltPlus.setText("+1°");
                tvTiltAngle.setText(String.format(Locale.US, "%.0f°", model.stairAngleDeg));
            }
        }
        // Parrilla vista desde arriba: el renglon de grupos maneja las varillas y la inclinacion la altura.
        boolean grill = grillTurn();
        if (grill) {
            CubeBox.Grill g = model.cubeData != null ? model.cubeData.grill : null;
            tvBrushStrokeLabel.setText("Varillas | altura parrilla:");
            tvStrokeCount.setText(String.valueOf(g != null ? g.bars : model.cubeGrillBars));
            btnTiltMinus.setText("-");
            btnTiltPlus.setText("+");
            tvTiltAngle.setText(String.format(Locale.US, "%.0f", g != null ? g.height : model.cubeGrillHeightCm));
        }
        if (framePickTurn() && !grill) {
            // Pieza elegida en la vista (no escalera): el renglon de cantidad es de ella.
            String lb = frameLabel();
            if (lb != null) {
                tvBrushStrokeLabel.setText(lb);
                String ct = frameCountText();
                if (ct != null) tvStrokeCount.setText(ct);
            }
        }
        btnToggleBrush.setText(workshop3DView.isBrushMode() ? "Pincel: ON" : "Pincel: OFF");
        syncZoomButton();
        btnDeletePost.setText(workshop3DView.isDeletePostMode() ? "Borrando: ON" : "Borrar Poste");

        btnPostMode.setText(model.brushPostMode == 0 ? "Poste: Largo"
                : (model.brushPostMode == 1 ? "Poste: Corto"
                : (model.brushPostMode == 2 ? "Poste: Corto interc." : "Poste: Anclaje")));
        btnBrushAlt.setText(model.brushAltOn ? "Interc. material: ON" : "Interc. material: OFF");
        // Cubo: "Tamaño poste corto" es el largo de las patas (salvo que el grupo en turno sea de postes cortos).
        boolean legTurn = legTurn();
        boolean shortActive = tpl || legTurn || grill || (s != null && (s.postMode == 1 || s.postMode == 2));
        tvShortLabel.setText(grill ? "Altura de parrilla (largo de los PTR):"
                : tpl ? "Tamaño tramo corto:" : (legTurn ? "Largo de las patas:" : "Tamaño poste corto:"));
        tvShortLen.setText(grill ? LocalizationHelper.formatShortLength(grillPostLen(), model.unitSystem)
                : tpl ? LocalizationHelper.formatShortLength(model.altShortLenCm, model.unitSystem)
                : legTurn ? (model.cubeLegCm > 0.0 ? LocalizationHelper.formatShortLength(model.cubeLegCm, model.unitSystem)
                : "Sin patas")
                : (shortActive ? LocalizationHelper.formatShortLength(shortLenOf(s), model.unitSystem) : "—"));
        btnShortMinus.setAlpha(shortActive ? 1f : 0.4f);
        btnShortPlus.setAlpha(shortActive ? 1f : 0.4f);

        // Distancia al marco: solo cuando hay soleras; controla unicamente la solera (y su espejo) en turno.
        boolean hasSolera = false;
        for (ProjectModel.CustomStroke st : model.customStrokes) {
            if (st.solera) hasSolera = true;
        }
        boolean stairAnchor = model.shape.isStair();
        llSoleraRow.setVisibility(model.shape.isStepStair() ? View.GONE
                : ((hasSolera || stairAnchor) ? View.VISIBLE : View.GONE));
        ((TextView) findViewById(R.id.tvSoleraLabel)).setText(
                stairAnchor ? "Distancia al marco (poste de anclaje):" : "Distancia al marco:");
        if (stairAnchor) {
            tvSoleraDist.setText(LocalizationHelper.formatShortLength(Math.max(0.0, model.anchorDropCm), model.unitSystem));
        } else if (hasSolera) {
            tvSoleraDist.setText(LocalizationHelper.formatShortLength(Math.max(0.0, model.soleraDistCm), model.unitSystem));
        }
        if (grill) llSoleraRow.setVisibility(View.GONE);
        if (model.shape.isCube()) {
            // Cubo: el boton de distancia solo sirve para la solera de las patas en turno (distancia al piso).
            ProjectModel.CustomStroke ks = skirtTurn() && model.cubeLegCm > 0.0 ? activeStroke() : null;
            llSoleraRow.setVisibility(ks != null && !grill ? View.VISIBLE : View.GONE);
            if (ks != null) {
                ((TextView) findViewById(R.id.tvSoleraLabel)).setText("Distancia de la solera al piso:");
                tvSoleraDist.setText(LocalizationHelper.formatShortLength(skirtFloorShown(ks), model.unitSystem));
            }
        }
        refreshToolRows(tpl, legTurn, shortActive, grill);
    }

    /**
     * Muestra solo los botones que sirven en este momento (plantilla en turno, parte que se esta editando, parrilla
     * vista desde arriba...); los que no hacen nada se ocultan y regresan cuando se necesitan.
     */
    private void refreshToolRows(boolean tpl, boolean legTurn, boolean shortActive, boolean grill) {
        boolean hel = model.shape.isStepStair();
        boolean cube = model.shape.isCube();
        boolean strokes = !model.customStrokes.isEmpty();
        boolean deleting = workshop3DView.isDeletePostMode();
        // Pincel / Borrar / Limpiar: no en la escalera helicoidal ni mientras se maneja la parrilla (en la escalera
        // recta el pincel dibuja postes verticales y Borrar quita postes).
        boolean straight = model.shape.isStraightStair();
        // (Helicoidal: solo el pincel, para dibujar el relleno sobre los peldaños.)
        llBrushRow.setVisibility(grill ? View.GONE : View.VISIBLE);
        // Borrar: solo si hay algo que borrar (postes del pincel o de la plantilla automatica); Limpiar: si hay grupos
        // dibujados o postes borrados que se pueden recuperar.
        boolean autoPieces = false;
        if (!cube) {
            for (ProjectModel.CutPiece p : model.innerSegments) {
                if (p.sourceStrokeIndex < 0 && !p.anchorPost && !p.solera && "Interior".equals(p.group)) {
                    autoPieces = true;
                    break;
                }
            }
        }
        boolean autoDeleted = model.autoDeleted != null && !model.autoDeleted.isEmpty();
        if (straight) {
            // Escalera recta: se borran postes de anclaje o verticales (no los barrotes de los peldaños).
            autoPieces = straightHasFloorPosts();
            autoDeleted = model.stairAnchorSkip != null && !model.stairAnchorSkip.isEmpty();
        }
        btnDeletePost.setVisibility((strokes || autoPieces || deleting) && !(hel && !straight) ? View.VISIBLE : View.GONE);
        findViewById(R.id.btnClearBrush).setVisibility((strokes || autoDeleted) && !(hel && !straight)
                ? View.VISIBLE : View.GONE);
        // Poste largo / corto e intercalado: solo para dibujar con el pincel.
        llPostRow.setVisibility(hel || grill ? View.GONE : View.VISIBLE);
        // Renglon de grupo e inclinacion.
        ProjectModel.CustomStroke s = activeStroke();
        boolean doorTurn = doorTurnNow();
        boolean skirt = skirtTurn();
        boolean countUse = (hel && !straightAngleTurn()) || stairPostTurn() || railTurn() || tpl || grill
                || (strokes && !(s != null && s.solera));
        // Solera de las patas: no se inclina (su boton de distancia al piso va en el renglon de distancia).
        boolean tiltUse = (hel && !stairPostTurn()) || grill || doorTurn || stairFrameTiltTurn()
                || (strokes && !skirt && !(s != null && s.postMode == 3 && model.shape.isStair()));
        if (pickTurn()) {
            // Pieza elegida en la escalera: la cantidad es de ella (si tiene); la inclinacion solo para los barrotes
            // de los peldaños (o la escalera recta sin relleno, con el pasamanos).
            boolean stepSel = pickSel == Workshop3DView.P_STEP || pickSel == Workshop3DView.P_INFILL;
            countUse = pickHasCount() && !(stepSel && straightAngleTurn());
            tiltUse = stepSel || (pickSel == Workshop3DView.P_HAND && straightAngleTurn());
        }
        if (framePickTurn() && !grill && !frameStrokePick()) {
            // Pieza elegida en las demas plantillas: cantidad solo si tiene; la inclinacion es la del marco del
            // pasamanos o el tamaño de la puerta del cubo.
            countUse = frameHasCount();
            tiltUse = (pickSel == Workshop3DView.G_FRAME && stairFrameTiltTurn())
                    || (pickSel == Workshop3DView.G_DOOR && doorTurn);
        }
        int cv = countUse ? View.VISIBLE : View.GONE;
        btnStrokeMinus.setVisibility(cv);
        btnStrokePlus.setVisibility(cv);
        tvStrokeCount.setVisibility(cv);
        int tv = tiltUse ? View.VISIBLE : View.GONE;
        btnTiltMinus.setVisibility(tv);
        btnTiltPlus.setVisibility(tv);
        tvTiltAngle.setVisibility(tv);
        View strokeRow = (View) tvBrushStrokeLabel.getParent();
        strokeRow.setVisibility(countUse || tiltUse ? View.VISIBLE : View.GONE);
        // Tamaño de poste corto / tramo corto / patas / PTR de la parrilla: solo cuando hace algo.
        llShortRow.setVisibility(!hel && shortActive ? View.VISIBLE : View.GONE);
    }

    /** Cubo con parrilla visto desde arriba (sin pincel ni borrar): los botones de abajo de la vista manejan la parrilla. */
    private boolean grillTurn() {
        return model.shape.isCube() && model.cubeGrillOn && model.cubeData != null && model.cubeData.grill != null
                && workshop3DView.isLookingDown() && !workshop3DView.isBrushMode() && !workshop3DView.isDeletePostMode();
    }

    /** Largo de los PTR de la parrilla que se esta usando (el ajustado por el motor si lo pedido no cabia). */
    private double grillPostLen() {
        CubeBox.Grill g = model.cubeData != null ? model.cubeData.grill : null;
        return g != null ? g.postLen : model.cubeGrillPostCm;
    }

    /** Parrilla: sube (+1) o baja (-1) la altura de 2 en 2 cm; en el 3D se mueve al momento con guias y cadenas. */
    private void changeGrillHeight(int dir) {
        CubeBox.Grill g = model.cubeData != null ? model.cubeData.grill : null;
        double cur = g != null ? g.height : model.cubeGrillHeightCm;
        double next = Math.max(0.0, cur + dir * CubeBox.GRILL_STEP_CM);
        if (g != null && next > g.maxHeight + 1e-6) {
            Toast.makeText(this, "La parrilla ya llegó arriba: alarga los PTR para subirla más", Toast.LENGTH_SHORT).show();
            next = g.maxHeight;
        }
        if (Math.abs(next - cur) < 1e-6) {
            if (dir < 0) Toast.makeText(this, "La parrilla ya está abajo (sobre el marco de arriba)", Toast.LENGTH_SHORT).show();
            return;
        }
        model.cubeGrillHeightCm = next;
        recalculateAll();
    }

    /** Parrilla: agrega o quita varillas (repartidas parejo, con 1 cm de luz libre minima). */
    private void changeGrillBars(int dir) {
        CubeBox.Grill g = model.cubeData != null ? model.cubeData.grill : null;
        int cur = g != null ? g.bars : model.cubeGrillBars;
        int next = cur + dir;
        if (next < 1) return;
        if (g != null && next > g.maxBars) {
            Toast.makeText(this, "Ya no caben más varillas: la luz libre mínima es 1 cm", Toast.LENGTH_SHORT).show();
            return;
        }
        model.cubeGrillBars = next;
        recalculateAll();
    }

    /** Parrilla: alarga o acorta los PTR de 1" que suben (de 5 en 5 cm). */
    private void changeGrillPost(int dir) {
        double cur = grillPostLen();
        double next = Math.max(5.0, Math.min(CubeBox.GRILL_POST_MAX_CM, cur + dir * CubeBox.GRILL_POST_STEP_CM));
        model.cubeGrillPostCm = next;
        recalculateAll();
        CubeBox.Grill g = model.cubeData != null ? model.cubeData.grill : null;
        if (g != null && dir < 0 && g.postLen > next + 1e-6) {
            model.cubeGrillPostCm = g.postLen;
            Toast.makeText(this, "Los PTR ya están en su largo mínimo (la guía y la barra deben caber)",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private ProjectModel.CustomStroke soleraTurnStroke() {
        int i = model.soleraActiveIndex;
        if (i < 0 || i >= model.customStrokes.size()) return null;
        ProjectModel.CustomStroke s = model.customStrokes.get(i);
        return s.solera ? s : null;
    }

    /** Acerca (-) o aleja (+) del marco, de centimetro en centimetro, la solera en turno y su espejo. */
    /** Distancia al piso de la solera de abajo de un grupo de las patas (como quedo, dentro de las patas). */
    private double skirtFloorShown(ProjectModel.CustomStroke ks) {
        CubeBox.Data d = model.cubeData;
        double f = Math.max(0.0, ks.floorCm);
        if (d != null && d.leg > 0.0) f = Math.min(f, Math.max(0.0, d.leg - 0.5 - d.skirtW));
        return f;
    }

    private void changeSoleraDist(int dir) {
        if (skirtTurn()) {
            // Solera de las patas: sube (+) o baja (-) su distancia al piso, de cm en cm.
            ProjectModel.CustomStroke ks = activeStroke();
            CubeBox.Data d = model.cubeData;
            double top = (d != null && d.leg > 0.0) ? Math.max(0.0, d.leg - 0.5 - d.skirtW) : 0.0;
            double cur = skirtFloorShown(ks);
            double next = Math.max(0.0, Math.min(top, cur + dir * shortStepCm()));
            if (Math.abs(next - cur) < 1e-6) {
                Toast.makeText(this, dir > 0 ? "La solera ya llegó arriba de las patas" : "La solera ya está en el piso",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            ks.floorCm = next;
            ks.skippedIndices.clear();
            recalculateAll();
            return;
        }
        if (model.shape.isStair()) {
            // Barandal de escalera: aumenta o disminuye cuanto sobresale hacia abajo el poste de anclaje con su placa.
            model.anchorDropCm = Math.max(0.0, model.anchorDropCm + dir * shortStepCm());
            recalculateAll();
            return;
        }
        ProjectModel.CustomStroke s = soleraTurnStroke();
        if (s == null) {
            Toast.makeText(this, "Dibuja una solera para ajustar su distancia al marco", Toast.LENGTH_SHORT).show();
            return;
        }
        s.distAdjCm += dir * shortStepCm();
        recalculateAll();
    }

    /** Aumenta o disminuye la cantidad de postes de anclaje dentro del rango permitido (siempre quedan los 2 de los extremos). */
    private void changePostCount(int dir) {
        if (model.shape.isStraightStair()) {
            // Escalera recta: postes de anclaje por lado (del 2o peldaño al penultimo, repartidos parejo).
            int maxA = model.straightData != null ? model.straightData.anchorMax : 2;
            int next = Math.max(1, model.stairAnchorCount) + dir;
            if (next < 1 || next > maxA) {
                Toast.makeText(this, next < 1 ? "Mínimo 1 poste por lado"
                        : "Ya no caben más postes de anclaje entre el 2o y el penúltimo peldaño", Toast.LENGTH_SHORT).show();
                return;
            }
            model.stairAnchorCount = next;
            model.stairAnchorCountR = 0;
            model.stairAnchorSkip = "";
            recalculateAll();
            return;
        }
        int cur = model.anchorPostsN > 0 ? model.anchorPostsN : 2;
        int next = cur + dir;
        int lo = Math.max(2, model.anchorPostsMin);
        int hi = Math.max(lo, model.anchorPostsMax);
        if (next < lo || next > hi) {
            Toast.makeText(this, next < lo
                    ? "No se puede: más de 2.00 m entre postes no está permitido."
                    : "No se puede: menos de 1.20 m entre postes no está permitido.", Toast.LENGTH_SHORT).show();
            return;
        }
        model.anchorPostCount = next;
        recalculateAll();
    }

    /** Largo actual (cm) de los postes cortos de un grupo (igual que el que usa el motor si aun no se define). */
    private double shortLenOf(ProjectModel.CustomStroke s) {
        if (s.shortLenCm > 0.0) return s.shortLenCm;
        return 1.0;
    }

    /** Paso del control de tamano de postes cortos: 1 cm (o 1/4 de pulgada en imperial). */
    private double shortStepCm() {
        return model.unitSystem == ProjectModel.UnitSystem.IMPERIAL ? 0.635 : 1.0;
    }

    private void setupLocaleAndUnitsSpinners() {
        spLanguage.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, LocalizationHelper.LANGUAGES));
        spUnitSystem.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{ProjectModel.UnitSystem.METRIC.label, ProjectModel.UnitSystem.IMPERIAL.label}));
        spCurrency.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, LocalizationHelper.CURRENCIES));

        spLanguage.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (syncingInputs) return;
                model.languageIndex = position;
                LocalizationHelper.LanguageEntry lang = LocalizationHelper.LANGUAGES[position];
                model.currencyCode = lang.defaultCurrencyCode;
                model.currencySymbol = lang.defaultCurrencySymbol;

                syncingInputs = true;
                for (int i = 0; i < LocalizationHelper.CURRENCIES.length; i++) {
                    if (LocalizationHelper.CURRENCIES[i].startsWith(lang.defaultCurrencyCode + " ")) {
                        spCurrency.setSelection(i);
                        break;
                    }
                }
                syncingInputs = false;
                recalculateAll();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        spUnitSystem.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (syncingInputs) return;
                ProjectModel.UnitSystem prev = model.unitSystem;
                ProjectModel.UnitSystem next = (position == 1) ? ProjectModel.UnitSystem.IMPERIAL : ProjectModel.UnitSystem.METRIC;
                if (prev == next) return;

                double wCm = LocalizationHelper.toCmFromInput(parseDouble(etWidthCm, 100.0), prev);
                double hCm = LocalizationHelper.toCmFromInput(parseDouble(etHeightCm, 100.0), prev);
                double dCm = LocalizationHelper.toCmFromInput(parseDouble(etDepthCm, 50.0), prev);
                double hubCm = LocalizationHelper.toCmFromInput(parseDouble(etHubDiameter, 0.0), prev);
                double scrapCm = LocalizationHelper.toCmFromInput(parseDouble(etMinScrapCm, 25.0), prev);
                double cornerCm = LocalizationHelper.toCmFromInput(parseDouble(etCornerRadius, 10.0), prev);
                double shortCm = LocalizationHelper.toCmFromInput(parseDouble(etAltShortLen, 15.0), prev);

                model.unitSystem = next;
                syncingInputs = true;
                etWidthCm.setText(String.format(Locale.US, "%.1f", LocalizationHelper.fromCmToInput(wCm, next)));
                etHeightCm.setText(String.format(Locale.US, "%.1f", LocalizationHelper.fromCmToInput(hCm, next)));
                etDepthCm.setText(String.format(Locale.US, "%.1f", LocalizationHelper.fromCmToInput(dCm, next)));
                etHubDiameter.setText(String.format(Locale.US, "%.1f", LocalizationHelper.fromCmToInput(hubCm, next)));
                etMinScrapCm.setText(String.format(Locale.US, "%.1f", LocalizationHelper.fromCmToInput(scrapCm, next)));
                etCornerRadius.setText(String.format(Locale.US, "%.1f", LocalizationHelper.fromCmToInput(cornerCm, next)));
                etAltShortLen.setText(String.format(Locale.US, "%.1f", LocalizationHelper.fromCmToInput(shortCm, next)));
                etFrameStockLen.setText(next == ProjectModel.UnitSystem.IMPERIAL ? "20.0" : "6.0");
                syncingInputs = false;
                recalculateAll();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        spCurrency.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (syncingInputs) return;
                String sel = LocalizationHelper.CURRENCIES[position];
                model.currencyCode = LocalizationHelper.currencyCodeFromItem(sel);
                model.currencySymbol = LocalizationHelper.currencySymbolFromItem(sel);
                recalculateAll();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    /** Casillas con su rotulo ya puesto: si la casilla se esconde, el rotulo tambien. */
    private final List<View[]> labeledFields = new ArrayList<>();

    /**
     * Pone el nombre FUERA de cada casilla: nombre corto al principio (a la izquierda) si la casilla va sola en su
     * renglon; nombre largo (o casilla en renglon compartido) arriba. Los precios llevan el signo "$" afuera.
     */
    private void addFieldLabels() {
        labelField(etWidthCm, "Ancho / Diámetro", false);
        labelField(etHeightCm, "Alto", false);
        labelField(etDepthCm, "Fondo", false);
        labelField(etCornerRadius, "Radio de las esquinas del marco", false);
        labelField(etHelRise, "Altura de cada escalón (16 a 22 cm)", false);
        labelField(etHelTreadWide, "Parte más ancha del peldaño (mínimo 35 cm)", false);
        labelField(etHelDiam, "Diámetro visto desde arriba (150 a 170 cm)", false);
        labelField(etHelPoleLen, "Largo del poste central, tubo 4 pulg. cédula 40 (cm)", false);
        labelField(etStairHeight, "Altura de la escalera: del piso a la cara del último escalón (cm)", false);
        labelField(etStairAngle, "Inclinación de la escalera (17° a 45°)", false);
        labelField(etStairWidth, "Ancho de la escalera: de la cara de afuera de una zanca a la de la otra (cm)", false);
        labelField(etStairHPostLen, "Postes horizontales: distancia de la orilla de la escalera a la pared (cm)", false);
        labelField(etStairTopTail, "Zanca quebrada: lo que sigue en horizontal atrás del último peldaño (cm)", false);
        labelField(etStringerPrice, "Precio del tramo (zancas)", true);
        labelField(etHelPoleTop, "Cuánto sobresale el tubo arriba del último escalón (cm; vacío = a ras del último escalón)", false);
        labelField(etHelPolePrice, "Precio de un tramo del tubo del poste", true);
        labelField(etHelLinkPrice, "Precio del tramo (postes de unión)", true);
        labelField(etHelRailHeight, "Altura del pasamanos: de la cara del escalón a la parte de arriba del pasamanos (cm)", false);
        labelField(etHelPostPrice, "Precio del tramo (postes del pasamanos)", true);
        labelField(etHelBarPrice, "Precio del tramo (barandas inclinadas)", true);
        labelField(etHelHandPrice, "Precio del tramo (pasamanos)", true);
        labelField(etHingePrice, "Precio de cada bisagra", true);
        labelField(etLockPrice, "Precio de la chapa", true);
        labelField(etFrameGauge, "Calibre (texto libre)", false);
        labelField(etFrameStockLen, "Largo del tramo", false);
        labelField(etFrameStockPrice, "Precio del tramo", true);
        labelField(etPostPrice, "Precio del tramo de postes", true);
        labelField(etSkirtPrice, "Precio del tramo de solera", true);
        labelField(etAltPrice, "Precio del tramo alterno", true);
        labelField(etAltShortLen, "Largo de cada tramo corto (desde el marco)", false);
        labelField(etInfillPrice, "Precio del tramo", true);
        labelField(etHubDiameter, "Núcleo Ø", false);
        labelField(etHubRingDiam, "Diámetro exterior del aro de PTR rolado", false);
        labelField(etDoorPrice, "Precio del tramo (marco de la puerta)", true);
        labelField(etStairDoorInfPrice, "Precio del tramo (postes del relleno de la puerta)", true);
        labelField(etCubeLeg, "Altura de las patas (0 = sin patas)", false);
        labelField(etHubPrice, "Precio del tramo (pieza del centro)", true);
        labelField(etKerfMm, "Disco (mm)", false);
        labelField(etMinScrapCm, "Sobrante útil", false);
        labelField(etLaborCost, "Mano de obra", true);
        labelField(etConsumables, "Consumibles", true);
        labelField(etPaintCost, "Pintura", true);
        final View content = findViewById(android.R.id.content);
        content.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            for (View[] pr : labeledFields) {
                int vis = pr[0].getVisibility();
                if (pr[1].getVisibility() != vis) pr[1].setVisibility(vis);
            }
        });
    }

    private void labelField(EditText et, String label, boolean price) {
        if (et == null || !(et.getParent() instanceof LinearLayout)) return;
        LinearLayout parent = (LinearLayout) et.getParent();
        int idx = parent.indexOfChild(et);
        LinearLayout.LayoutParams ol = (LinearLayout.LayoutParams) et.getLayoutParams();
        boolean alone = ol.width == android.view.ViewGroup.LayoutParams.MATCH_PARENT;
        boolean left = alone && label.length() <= 16;

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(left ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        wrap.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(ol.width,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, ol.weight);
        wl.setMarginStart(ol.getMarginStart());
        wl.setMarginEnd(ol.getMarginEnd());
        wl.topMargin = ol.topMargin;
        wl.bottomMargin = ol.bottomMargin;
        wrap.setLayoutParams(wl);
        wrap.setVisibility(et.getVisibility());

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(android.graphics.Color.parseColor("#CBD5E1"));
        tv.setTextSize(11f);
        LinearLayout row = wrap;
        if (left) {
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.setMarginEnd(dp(8));
            wrap.addView(tv, tl);
        } else {
            wrap.addView(tv, new LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            wrap.addView(row, new LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if (price) {
            TextView cur = new TextView(this);
            cur.setText("$");
            cur.setTextColor(android.graphics.Color.parseColor("#E2E8F0"));
            cur.setTextSize(15f);
            cur.setTypeface(null, android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            cl.setMarginEnd(dp(4));
            row.addView(cur, cl);
        }
        parent.removeViewAt(idx);
        row.addView(et, new LinearLayout.LayoutParams(0, ol.height, 1f));
        parent.addView(wrap, idx);
        labeledFields.add(new View[]{et, wrap});
    }

    private void setupLiveTextWatchers() {
        TextWatcher liveWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!syncingInputs) recalculateAll();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        };

        etWidthCm.addTextChangedListener(liveWatcher);
        etHeightCm.addTextChangedListener(liveWatcher);
        etDepthCm.addTextChangedListener(liveWatcher);
        etSkirtPrice.addTextChangedListener(liveWatcher);
        etCornerRadius.addTextChangedListener(liveWatcher);
        etLaborCost.addTextChangedListener(liveWatcher);
        etConsumables.addTextChangedListener(liveWatcher);
        etPaintCost.addTextChangedListener(liveWatcher);
        etAltPrice.addTextChangedListener(liveWatcher);
        etAltShortLen.addTextChangedListener(liveWatcher);
        etHubDiameter.addTextChangedListener(liveWatcher);
        etHubRingDiam.addTextChangedListener(liveWatcher);
        etDoorPrice.addTextChangedListener(liveWatcher);
        etStairDoorInfPrice.addTextChangedListener(liveWatcher);
        etCubeLeg.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (syncingInputs) return;
                double v = LocalizationHelper.toCmFromInput(parseDouble(etCubeLeg, 0.0), model.unitSystem);
                model.cubeLegCm = Math.max(0.0, Math.min(CubeBox.LEG_MAX_CM, v));
                recalculateAll();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        etHubPrice.addTextChangedListener(liveWatcher);
        etFrameGauge.addTextChangedListener(liveWatcher);
        etHelRise.addTextChangedListener(liveWatcher);
        etHelTreadWide.addTextChangedListener(liveWatcher);
        etHelDiam.addTextChangedListener(liveWatcher);
        etHelPoleLen.addTextChangedListener(liveWatcher);
        etHelPolePrice.addTextChangedListener(liveWatcher);
        etHelPoleTop.addTextChangedListener(liveWatcher);
        etStairHeight.addTextChangedListener(liveWatcher);
        etStairAngle.addTextChangedListener(liveWatcher);
        etStairWidth.addTextChangedListener(liveWatcher);
        etStairHPostLen.addTextChangedListener(liveWatcher);
        etStairTopTail.addTextChangedListener(liveWatcher);
        etStringerPrice.addTextChangedListener(liveWatcher);
        etHelRailHeight.addTextChangedListener(liveWatcher);
        etHelLinkPrice.addTextChangedListener(liveWatcher);
        etHelPostPrice.addTextChangedListener(liveWatcher);
        etHelBarPrice.addTextChangedListener(liveWatcher);
        etHelHandPrice.addTextChangedListener(liveWatcher);
        etHingePrice.addTextChangedListener(liveWatcher);
        etLockPrice.addTextChangedListener(liveWatcher);
    }

    private void setupSpinners() {
        String[] shapes = new String[]{
                ProjectModel.ShapeType.RECTANGLE.label,
                ProjectModel.ShapeType.HEXAGON.label,
                ProjectModel.ShapeType.OCTAGON.label,
                ProjectModel.ShapeType.DOOR3.label,
                ProjectModel.ShapeType.CIRCLE.label,
                ProjectModel.ShapeType.ARCH.label,
                ProjectModel.ShapeType.ROUNDED.label,
                ProjectModel.ShapeType.STAIR_GUARD.label,
                ProjectModel.ShapeType.STAIR_RAIL.label,
                ProjectModel.ShapeType.STAIR_HELICAL.label,
                ProjectModel.ShapeType.STAIR_STRAIGHT.label,
                ProjectModel.ShapeType.STAIR_CENTRAL_TRI.label,
                ProjectModel.ShapeType.STAIR_TOP_TRI.label,
                ProjectModel.ShapeType.STAIR_BENT.label,
                ProjectModel.ShapeType.CUBE.label
        };
        spShape.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, shapes));

        spInfillType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, infillLabels(INFILL_ALL)));
        spHelHandStyle.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, HelicalRail.HAND_STYLES));
        String[] hinges = new String[Hardware.HINGES.length + 1];
        hinges[0] = "Sin bisagras";
        for (int i = 0; i < Hardware.HINGES.length; i++) hinges[i + 1] = Hardware.HINGES[i].name;
        spHingeType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, hinges));
        String[] locks = new String[Hardware.LOCKS.length + 1];
        locks[0] = "Sin cerradura / chapa";
        for (int i = 0; i < Hardware.LOCKS.length; i++) locks[i + 1] = Hardware.LOCKS[i].name;
        spLockType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, locks));

        // Marco: por defecto PTR Rectangular 2" x 1" Cal. 16 (igual que antes). Relleno: PTR Cuadrado 1" x 1" Cal. 18.
        int fCat = MaterialCatalog.categoryIndex("Perfil Rectangular (PTR)");
        int fSize = MaterialCatalog.sizeIndex(MaterialCatalog.CATEGORIES.get(fCat), "2\" x 1\"");
        int fGauge = MaterialCatalog.gaugeIndexStartingWith(
                MaterialCatalog.CATEGORIES.get(fCat).sizes.get(fSize), "Cal. 16 ");
        framePicker = new MaterialPicker(spFrameMaterial, spFrameProfile, spFrameGauge, etFrameGauge,
                fCat, fSize, fGauge);

        int iCat = MaterialCatalog.categoryIndex("PTR Cuadrado");
        int iSize = MaterialCatalog.sizeIndex(MaterialCatalog.CATEGORIES.get(iCat), "1\" x 1\"");
        int iGauge = MaterialCatalog.gaugeIndexStartingWith(
                MaterialCatalog.CATEGORIES.get(iCat).sizes.get(iSize), "Cal. 18 ");
        infillPicker = new MaterialPicker(spInfillMaterial, spInfillProfile, spInfillGauge, null,
                iCat, iSize, iGauge);

        // Material alterno (segundo material del pincel intercalado).
        // Por defecto se propone el tipo contrario al material de relleno (cuadrado <-> redondo).
        int[] altDef = MaterialCatalog.complementOf(infillPicker.size());
        int altSize = altDef[1];
        int altGauge = MaterialCatalog.matchGauge(MaterialCatalog.CATEGORIES.get(altDef[0]).sizes.get(altSize),
                infillPicker.gauge().label);
        altPicker = new MaterialPicker(spAltMaterial, spAltProfile, spAltGauge, null, altDef[0], altSize, altGauge);
        altPicker.onUserPick = () -> altCustom = true;

        // Angulo del marco de los escalones: solo angulos del catalogo (por defecto 2" x 2" de 1/4").
        List<MaterialCatalog.Category> angleCats = new ArrayList<>();
        for (MaterialCatalog.Category ct : MaterialCatalog.CATEGORIES) {
            if (!ct.sizes.isEmpty() && ct.sizes.get(0).angle) angleCats.add(ct);
        }
        anglePicker = new MaterialPicker(spStairAngleType, spStairAngleSize, spStairAngleGauge, null, 0, 0, 0);
        int aSize = MaterialCatalog.sizeIndex(angleCats.get(0), "2\" x 2\"");
        int aGauge = MaterialCatalog.gaugeIndexStartingWith(angleCats.get(0).sizes.get(aSize), "1/4\"");
        anglePicker.useCats(angleCats, 0, aSize, Math.max(0, aGauge));

        // Escalera recta: zancas de canal en C (por defecto 8" x 2" cal. 12) o PTR de 6" o mas.
        stringerPicker = new MaterialPicker(findViewById(R.id.spStringerType), findViewById(R.id.spStringerSize),
                findViewById(R.id.spStringerGauge), null, 0, 0, 0);
        MaterialCatalog.Category scc = MaterialCatalog.STRINGER_CATEGORIES.get(0);
        int zSize = Math.max(0, MaterialCatalog.sizeIndex(scc, "8\" x 2\" (peralte x ala)"));
        int zGauge = Math.max(0, MaterialCatalog.gaugeIndexStartingWith(scc.sizes.get(zSize), "Cal. 12"));
        stringerPicker.useCats(MaterialCatalog.STRINGER_CATEGORIES, 0, zSize, zGauge);
        spStringerWeb.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Cara larga (alma) por fuera", "Cara larga (alma) por dentro (hacia los escalones)"}));
        spStairAnchorSide.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Sin postes de anclaje", "Del lado izquierdo", "Del lado derecho", "De los dos lados"}));
        spStairFlights.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                StraightStair.FLIGHT_OPTIONS));

        // Material de los postes de anclaje (por defecto igual al del marco; solo se usa si se marca "otro material").
        postPicker = new MaterialPicker(spPostType, spPostSize, spPostGauge, null, fCat, fSize, fGauge);

        // Cubo: solera alrededor de las patas (por defecto solera de 1/8" x 1 1/2").
        int sCat = MaterialCatalog.categoryIndex("Solera");
        MaterialCatalog.Category sct = MaterialCatalog.CATEGORIES.get(sCat);
        int sSize = 0;
        for (int i = 0; i < sct.sizes.size(); i++) {
            if (sct.sizes.get(i).profileName.equals(model.cubeSkirtProfileName)) sSize = i;
        }
        skirtPicker = new MaterialPicker(findViewById(R.id.spSkirtType), findViewById(R.id.spSkirtSize),
                findViewById(R.id.spSkirtGauge), null, sCat, sSize, 0);

        // Marco rectangular con puertas: el marco de las hojas, de inicio PTR cuadrado de 1" cal. 14.
        int dCat = MaterialCatalog.categoryIndex("PTR Cuadrado");
        int dSize = Math.max(0, MaterialCatalog.sizeIndex(MaterialCatalog.CATEGORIES.get(dCat), "1\" x 1\""));
        int dGauge = Math.max(0, MaterialCatalog.gaugeIndexStartingWith(
                MaterialCatalog.CATEGORIES.get(dCat).sizes.get(dSize), "Cal. 14"));
        doorPicker = new MaterialPicker(findViewById(R.id.spDoorType), findViewById(R.id.spDoorSize),
                findViewById(R.id.spDoorGauge), null, dCat, dSize, dGauge);
        spDoorCount.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{
                "Sin puerta (el marco es la pieza, como siempre)",
                "1 puerta",
                "2 puertas (una abre a la izquierda y otra a la derecha)"}));
        spDoorCount.setOnItemSelectedListener(new SimpleSelect() {
            @Override
            void picked(int pos) {
                if (syncingInputs) return;
                recalculateAll();
            }
        });

        // Modo radial: pieza del centro. Tubo: solo tubo redondo (mecanico o cedula); aro: solo PTR (cuadrado o
        // rectangular) que se rola al diametro que se pida.
        hubPicker = new MaterialPicker(findViewById(R.id.spHubType), findViewById(R.id.spHubSize),
                findViewById(R.id.spHubGauge), null, 0, 0, 0);
        useHubCats(1);
        spHubPiece.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{
                "Sin pieza en el centro",
                "Tubo redondo del catálogo",
                "Aro de PTR rolado del catálogo"}));
        spHubPiece.setOnItemSelectedListener(new SimpleSelect() {
            @Override
            void picked(int pos) {
                if (syncingInputs) return;
                if (pos > 0 && pos != hubCatsKind) useHubCats(pos);
                recalculateAll();
            }
        });

        // Escalera helicoidal: poste de union (angulo 1" x 1/8"), postes del pasamanos (PTR 3/4", igual que la baranda
        // para que la baranda salga entera en espiral), barandas
        // inclinadas (PTR 3/4") y pasamanos (tubo redondo 1 1/2"). Todo con el catalogo completo.
        helLinkPicker = newPicker(R.id.spHelLinkType, R.id.spHelLinkSize, R.id.spHelLinkGauge,
                "Ángulo de Acero Lados Iguales (A-36)", "1\" x 1\"", "1/8\"");
        helPostPicker = newPicker(R.id.spHelPostType, R.id.spHelPostSize, R.id.spHelPostGauge,
                "PTR Cuadrado", "3/4\" x 3/4\"", "Cal. 18 ");
        helBarPicker = newPicker(R.id.spHelBarType, R.id.spHelBarSize, R.id.spHelBarGauge,
                "PTR Cuadrado", "3/4\" x 3/4\"", "Cal. 18 ");
        helHandPicker = newPicker(R.id.spHelHandType, R.id.spHelHandSize, R.id.spHelHandGauge,
                "Tubo Redondo Mecánico", "1 1/2\"", "Cal. 16 ");

        // Cara ancha al frente y atras en cada material que puede ser cuadrado / rectangular. Sin marcar queda como
        // siempre (cara angosta al frente); la baranda inclinada ya iba con la cara ancha al frente (marcada).
        framePicker.addWideBox(false);
        infillPicker.addWideBox(false);
        altPicker.addWideBox(false);
        postPicker.addWideBox(false);
        helLinkPicker.addWideBox(false);
        helPostPicker.addWideBox(false);
        helBarPicker.addWideBox(true);
        helHandPicker.addWideBox(false);
        // Escaleras: postes del relleno de la puerta (de inicio PTR cuadrado de 3/4" cal. 18).
        stairDoorInfPicker = newPicker(R.id.spStairDoorInfType, R.id.spStairDoorInfSize, R.id.spStairDoorInfGauge,
                "PTR Cuadrado", "3/4\" x 3/4\"", "Cal. 18 ");
        stairDoorInfPicker.addWideBox(false);
        hubPicker.addWideBox(false);
        doorPicker.addWideBox(false);

        spPlateThick.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"1/4\" (6.35 mm)", "1/2\" (12.70 mm)"}));
        spHelFront.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Cara recta", "Cara curva (sigue el diámetro de la escalera)"}));

        spAltTemplate.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{
                "Sin intercalar",
                "Plantilla 1: un tramo corto y uno largo a cada lado",
                "Plantilla 2: dos cortos al centro y un largo a cada lado"}));
        spAltTemplate.setOnItemSelectedListener(new SimpleSelect() {
            @Override
            void picked(int pos) {
                if (syncingInputs) return;
                int prev = model.altTemplate;
                if (pos == prev) return;
                if (pos != 0) {
                    // Plantilla 1: largo, corto, largo (3 piezas) y sube de 2 en 2.
                    // Plantilla 2: largo, corto, corto, largo (4 piezas) y sube de 3 en 3.
                    int start = (pos == 2) ? 4 : 3;
                    model.infillCount = start;
                    tvBarCount.setText(String.valueOf(start));
                    if (model.enableSecondDirection) {
                        model.secondCount = start;
                        tvSecondCount.setText(String.valueOf(start));
                    }
                    boolean ok = model.infillType == ProjectModel.InfillType.VERTICAL
                            || model.infillType == ProjectModel.InfillType.HORIZONTAL
                            || model.infillType == ProjectModel.InfillType.DIAGONAL
                            || model.infillType == ProjectModel.InfillType.CROSS_HV;
                    if (!ok) {
                        Toast.makeText(MainActivity.this,
                                "El intercalado aplica a barrotes Verticales, Horizontales, Diagonales y Cruz",
                                Toast.LENGTH_LONG).show();
                    }
                }
                model.altTemplate = pos;
                recalculateAll();
            }
        });

        AdapterView.OnItemSelectedListener recalcListener = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (syncingInputs) return;
                if (parent == spInfillType && silentInfillPos >= 0) {
                    int expected = silentInfillPos;
                    silentInfillPos = -1;
                    if (position == expected) return; // cambio hecho por codigo (Pincel / Borrar): no tocar los modos
                }
                if (parent == spInfillType && infillAt(position) == ProjectModel.InfillType.CUSTOM_BRUSH) {
                    enableBrush(true);
                    return;
                }
                if (parent == spInfillType && infillAt(position) == ProjectModel.InfillType.CROSS_X
                        && model.infillType != ProjectModel.InfillType.CROSS_X) {
                    // Equis: arranca con 1 y 1 (la X de siempre); con + / - de Sentido 1 y 2 se arma la cuadricula.
                    model.infillCount = 1;
                    model.secondCount = 1;
                    tvBarCount.setText("1");
                    tvSecondCount.setText("1");
                }
                if (parent == spInfillType && infillAt(position) == ProjectModel.InfillType.CROSS_HV
                        && model.infillType != ProjectModel.InfillType.CROSS_HV) {
                    // Cruz: arranca con 1 vertical y 1 horizontal (la cruz de siempre); con + / - de
                    // Sentido 1 y Sentido 2 se agregan o quitan barrotes repartidos parejo.
                    model.infillCount = 1;
                    model.secondCount = 1;
                    tvBarCount.setText("1");
                    tvSecondCount.setText("1");
                }
                recalculateAll();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        };

        spShape.setOnItemSelectedListener(recalcListener);
        spInfillType.setOnItemSelectedListener(recalcListener);
        spPlateThick.setOnItemSelectedListener(recalcListener);
        spHelFront.setOnItemSelectedListener(recalcListener);
        spStringerWeb.setOnItemSelectedListener(recalcListener);
        spStairAnchorSide.setOnItemSelectedListener(recalcListener);
        spStairFlights.setOnItemSelectedListener(recalcListener);
        spHelHandStyle.setOnItemSelectedListener(recalcListener);
        spHingeType.setOnItemSelectedListener(recalcListener);
        spLockType.setOnItemSelectedListener(recalcListener);
    }

    /** Lista de material (tipo, medida, calibre) con una seleccion inicial buscada por nombre. */
    private MaterialPicker newPicker(int typeId, int sizeId, int gaugeId, String cat, String size, String gaugePrefix) {
        int ci = MaterialCatalog.categoryIndex(cat);
        MaterialCatalog.Category ct = MaterialCatalog.CATEGORIES.get(ci);
        int si = MaterialCatalog.sizeIndex(ct, size);
        int gi = MaterialCatalog.gaugeIndexStartingWith(ct.sizes.get(si), gaugePrefix);
        return new MaterialPicker(findViewById(typeId), findViewById(sizeId), findViewById(gaugeId), null, ci, si, gi);
    }

    /** Pone "Dibujo libre con Pincel" por codigo sin que el aviso diferido del Spinner cambie el modo activo. */
    private void selectBrushInfillSilently() {
        int bp = infillPos(ProjectModel.InfillType.CUSTOM_BRUSH);
        if (bp < 0) return;
        if (spInfillType.getSelectedItemPosition() != bp) {
            silentInfillPos = bp;
            spInfillType.setSelection(bp);
        }
    }

    private static String[] infillLabels(ProjectModel.InfillType[] opts) {
        String[] l = new String[opts.length];
        for (int i = 0; i < opts.length; i++) l[i] = opts[i].label;
        return l;
    }

    /** Plantilla del interior que esta en la posicion pos de la lista actual. */
    private ProjectModel.InfillType infillAt(int pos) {
        if (pos < 0 || pos >= infillOpts.length) return infillOpts[0];
        return infillOpts[pos];
    }

    private int infillPos(ProjectModel.InfillType t) {
        for (int i = 0; i < infillOpts.length; i++) {
            if (infillOpts[i] == t) return i;
        }
        return -1;
    }

    /** Cambia la lista de plantillas del interior (completa o la de la escalera) conservando la elegida si existe. */
    private void setInfillOptions(ProjectModel.InfillType[] want) {
        if (want == infillOpts) return;
        ProjectModel.InfillType cur = infillAt(spInfillType.getSelectedItemPosition());
        infillOpts = want;
        int pos = Math.max(0, infillPos(cur));
        silentInfillPos = pos;
        spInfillType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, infillLabels(want)));
        spInfillType.setSelection(pos);
    }

    /** Escalera helicoidal: el + / - de barrotes del peldaño sube o baja los barrotes de la plantilla elegida. */
    private void changeStepBars(int dir) {
        findViewById(dir > 0 ? R.id.btnPlusBar : R.id.btnMinusBar).performClick();
        if (model.infillType == ProjectModel.InfillType.CROSS_HV && model.enableSecondDirection) {
            // Cruz con doble sentido: tambien los del otro sentido, para que la cruz crezca pareja.
            findViewById(dir > 0 ? R.id.btnPlusSecond : R.id.btnMinusSecond).performClick();
        }
    }

    /** Casillas (campos de texto y listas) con fondo blanco y letra oscura, para que se lean bien. */
    private void whiteInputs(View v) {
        if (v instanceof EditText) {
            EditText et = (EditText) v;
            et.setBackgroundColor(android.graphics.Color.WHITE);
            et.setTextColor(android.graphics.Color.parseColor("#0F172A"));
            et.setHintTextColor(android.graphics.Color.parseColor("#94A3B8"));
        } else if (v instanceof Spinner) {
            v.setBackgroundColor(android.graphics.Color.WHITE);
        } else if (v instanceof CheckBox) {
            // Casillas para marcar: cuadro con fondo blanco.
            WhiteCheckDrawable.apply((CheckBox) v);
        } else if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) whiteInputs(g.getChildAt(i));
        }
    }

    /** Arma los renglones de pintura (color, litros y precio por litro) de cada seccion. */
    private void setupPaintRows() {
        int[] ids = {R.id.llPaintFrame, R.id.llPaintInfill, R.id.llPaintPole, R.id.llPaintLink, R.id.llPaintPost,
                R.id.llPaintBar, R.id.llPaintHand};
        for (int k = 0; k < ids.length; k++) {
            paintRows[k] = buildPaintRow(findViewById(ids[k]), "Color / pintura: " + PaintColors.SECTIONS[k]);
        }
    }

    private PaintRow buildPaintRow(LinearLayout box, String title) {
        final PaintRow r = new PaintRow();
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(android.graphics.Color.parseColor("#CBD5E1"));
        tv.setTextSize(11f);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = dp(6);
        box.addView(tv, tl);

        r.sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, PaintColors.NAMES) {
            @Override
            public View getView(int pos, View cv, android.view.ViewGroup parent) {
                return tintColorItem(super.getView(pos, cv, parent), pos);
            }

            @Override
            public View getDropDownView(int pos, View cv, android.view.ViewGroup parent) {
                return tintColorItem(super.getDropDownView(pos, cv, parent), pos);
            }
        };
        r.sp.setAdapter(ad);
        r.sp.setBackgroundColor(android.graphics.Color.WHITE);
        box.addView(r.sp, new LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        r.liters = paintField("Litros a usar");
        r.price = paintField("Precio por litro $");
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        l2.setMarginStart(dp(6));
        row.addView(r.liters, l1);
        row.addView(r.price, l2);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        rl.topMargin = dp(4);
        box.addView(row, rl);
        r.inputs = row;
        row.setVisibility(View.GONE);

        r.sp.setOnItemSelectedListener(new SimpleSelect() {
            @Override
            void picked(int pos) {
                if (pos == r.last) return;
                r.last = pos;
                r.inputs.setVisibility(pos > 0 ? View.VISIBLE : View.GONE);
                recalculateAll();
            }
        });
        TextWatcher tw = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence cs, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence cs, int a, int b, int c) {
                if (!syncingInputs) recalculateAll();
            }

            @Override
            public void afterTextChanged(Editable e) {
            }
        };
        r.liters.addTextChangedListener(tw);
        r.price.addTextChangedListener(tw);
        return r;
    }

    private EditText paintField(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(android.graphics.Color.parseColor("#64748B"));
        et.setTextColor(android.graphics.Color.parseColor("#0F172A"));
        et.setBackgroundColor(android.graphics.Color.WHITE);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        et.setPadding(dp(8), dp(4), dp(8), dp(4));
        et.setTextSize(13f);
        return et;
    }

    /** Muestra cada color de la lista con su propio color de fondo. */
    private View tintColorItem(View v, int pos) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            int c = PaintColors.color(pos);
            if (c == 0) {
                t.setBackgroundColor(android.graphics.Color.WHITE);
                t.setTextColor(android.graphics.Color.parseColor("#0F172A"));
            } else {
                t.setBackgroundColor(c);
                int lum = (android.graphics.Color.red(c) * 299 + android.graphics.Color.green(c) * 587
                        + android.graphics.Color.blue(c) * 114) / 1000;
                t.setTextColor(lum > 140 ? android.graphics.Color.BLACK : android.graphics.Color.WHITE);
            }
        }
        return v;
    }

    /** Pasa los renglones de pintura al modelo. */
    private void readPaintRows() {
        for (int k = 0; k < paintRows.length; k++) {
            PaintRow r = paintRows[k];
            if (r == null) continue;
            int c = r.sp.getSelectedItemPosition();
            double l = Math.max(0.0, parseDouble(r.liters, 0.0));
            double p = Math.max(0.0, parseDouble(r.price, 0.0));
            switch (k) {
                case 0: model.paintFrameColor = c; model.paintFrameLiters = l; model.paintFramePrice = p; break;
                case 1: model.paintInfillColor = c; model.paintInfillLiters = l; model.paintInfillPrice = p; break;
                case 2: model.paintPoleColor = c; model.paintPoleLiters = l; model.paintPolePrice = p; break;
                case 3: model.paintLinkColor = c; model.paintLinkLiters = l; model.paintLinkPrice = p; break;
                case 4: model.paintPostColor = c; model.paintPostLiters = l; model.paintPostPrice = p; break;
                case 5: model.paintBarColor = c; model.paintBarLiters = l; model.paintBarPrice = p; break;
                default: model.paintHandColor = c; model.paintHandLiters = l; model.paintHandPrice = p; break;
            }
        }
    }

    private void enableBrush(boolean on) {
        if (on) {
            stairRailPicked = false;
            if (!model.shape.isStepStair()) selectBrushInfillSilently();
            clearPick();
        }
        workshop3DView.setBrushMode(on, this::recalculateAll);
        recalculateAll();
    }

    private void toggleDeletePostMode() {
        boolean next = !workshop3DView.isDeletePostMode();
        if (next) {
            // Con una plantilla automatica (verticales, horizontales, cruz...) NO se cambia a pincel: asi se borra
            // solo el poste que se toque y los demas se quedan.
            boolean autoInfill = model.infillType != ProjectModel.InfillType.CUSTOM_BRUSH
                    && model.infillType != ProjectModel.InfillType.NONE && model.customStrokes.isEmpty();
            if (!autoInfill && !model.shape.isStraightStair()) selectBrushInfillSilently();
            clearPick();
        }
        workshop3DView.setDeletePostMode(next, this::recalculateAll);
        recalculateAll();
    }

    private void setupButtons() {
        findViewById(R.id.btnView2D).setOnClickListener(v -> {
            workshop3DView.setDeletePostMode(false, null);
            enableBrush(false);
            workshop3DView.setPresetView(0f, 0f);
        });
        findViewById(R.id.btnView3D).setOnClickListener(v -> {
            workshop3DView.setDeletePostMode(false, null);
            enableBrush(false);
            workshop3DView.setPresetView(-24f, 32f);
        });
        findViewById(R.id.btnViewEdge).setOnClickListener(v -> {
            workshop3DView.setDeletePostMode(false, null);
            enableBrush(false);
            workshop3DView.setPresetView(-12f, 75f);
        });

        // Ya no hay boton de zoom: con dos dedos se acerca, aleja y mueve el dibujo en cualquier momento (tambien con
        // el pincel o borrando). Los botones de vista regresan a la vista general.
        btnZoom3D.setVisibility(View.GONE);

        btnToggleBrush.setOnClickListener(v -> enableBrush(!workshop3DView.isBrushMode()));
        btnDeletePost.setOnClickListener(v -> toggleDeletePostMode());

        findViewById(R.id.btnClearBrush).setOnClickListener(v -> {
            model.customStrokes.clear();
            model.activeStrokeIndex = -1;
            model.brushTiltAdjustDeg = 0.0;
            // Tambien regresan los postes de la plantilla automatica que se habian borrado.
            model.autoDeleted = "";
            model.autoDeletedSig = "";
            model.cubeSkirtCount = 0;
            model.stairAnchorSkip = "";
            workshop3DView.setDeletePostMode(false, null);
            recalculateAll();
        });
        workshop3DView.setOnRailSide(opt -> {
            // Pasamanos arrastrado al otro lado en la vista 3D.
            model.stairRailSide = opt;
            lastRailSingle = opt;
            stairRailPicked = true;
            recalculateAll();
            Toast.makeText(this, opt == 1 ? "Barandal del lado izquierdo" : "Barandal del lado derecho",
                    Toast.LENGTH_SHORT).show();
        });
        // Escaleras: tocar una pieza la elige (se resalta y los botones de cantidad son de ella); dos toques rapidos
        // abren el menu rapido con sus casillas. El pincel sobre un peldaño pone su relleno.
        // En las demas plantillas tambien: tocar = elegir (resaltar y cantidades), dos toques = sus casillas.
        workshop3DView.setOnPick(this::onViewPick);
        workshop3DView.setOnStepInfill(this::applyStepInfill);
        // Escaleras: puertas al inicio y / o arriba (se ofrecen al tocar el pasamanos o el barandal).
        cbStairDoorBottom.setOnCheckedChangeListener((b, c) -> {
            if (syncingInputs) return;
            setStairDoor(StairDoor.BOTTOM, c);
        });
        cbStairDoorTop.setOnCheckedChangeListener((b, c) -> {
            if (syncingInputs) return;
            setStairDoor(StairDoor.TOP, c);
        });
        findViewById(R.id.btnStairDoorBarsMinus).setOnClickListener(v -> changeStairDoorBars(-1));
        findViewById(R.id.btnStairDoorBarsPlus).setOnClickListener(v -> changeStairDoorBars(1));
        // Arrastrar las bisagras de la puerta de la escalera a la otra orilla.
        workshop3DView.setOnStairDoorHinge(this::moveStairDoorHinge);

        findViewById(R.id.btnStrokeMinus).setOnClickListener(v -> {
            if (grillTurn()) {
                changeGrillBars(-1);
                return;
            }
            if (pickCount(-1)) return;
            if (framePickCount(-1)) return;
            if (railTurn()) {
                changeStairRailCount(-1);
                return;
            }
            if (model.shape.isStepStair() && !stairPostTurn()) {
                changeStepBars(-1);
                return;
            }
            if (templateTurn()) {
                findViewById(R.id.btnMinusBar).performClick();
                return;
            }
            ProjectModel.CustomStroke s = activeStroke();
            // Pincel intercalado: la cantidad sube y baja de 2 en 2 (centro + uno distinto a cada lado).
            int step = (s != null && s.altMaterial) ? 2 : 1;
            if (s != null && s.copies > 1) {
                s.copies = Math.max(1, s.copies - step);
                s.skippedIndices.clear();
                s.skippedPanels = "";
                recalculateAll();
            }
        });

        findViewById(R.id.btnStrokePlus).setOnClickListener(v -> {
            if (grillTurn()) {
                changeGrillBars(1);
                return;
            }
            if (pickCount(1)) return;
            if (framePickCount(1)) return;
            if (railTurn()) {
                changeStairRailCount(1);
                return;
            }
            if (model.shape.isStepStair() && !stairPostTurn()) {
                changeStepBars(1);
                return;
            }
            if (templateTurn()) {
                findViewById(R.id.btnPlusBar).performClick();
                return;
            }
            ProjectModel.CustomStroke s = activeStroke();
            if (s != null && s.solera) {
                Toast.makeText(this, "La solera es una sola pieza entera.", Toast.LENGTH_SHORT).show();
            } else if (s != null) {
                int step = s.altMaterial ? 2 : 1;
                int cap = Math.max(1, Math.min(40, model.maxAllowedCopiesForActiveStroke));
                if (s.copies + step <= cap) {
                    s.copies += step;
                    s.skippedIndices.clear();
                    s.skippedPanels = "";
                    recalculateAll();
                } else {
                    Toast.makeText(this, s.cubeFace == CubeBox.STROKE_SKIRT
                            ? "Ya no cabe otra solera en las patas (alárgalas o baja la distancia al piso)"
                            : "Límite alcanzado: no cabe otro poste con mínimo 1.0 cm de luz libre.",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

        findViewById(R.id.btnTiltMinus).setOnClickListener(v -> {
            if (grillTurn()) {
                changeGrillHeight(-1);
                return;
            }
            if (stairPostTurn()) return;
            if (straightAngleTurn()) {
                changeStraightAngle(-1.0);
                return;
            }
            if (model.shape.isStepStair()) {
                changeHelTilt(-5.0);
                return;
            }
            if (doorTurnNow()) {
                changeDoorSize(-1);
                return;
            }
            if (skirtTurn()) return;
            if (stairFrameTiltTurn()) {
                changeStairTilt(-5.0);
                return;
            }
            ProjectModel.CustomStroke s = activeStroke();
            if (s != null) {
                s.angleOffsetDeg = Math.max(-75.0, s.angleOffsetDeg - 5.0);
            } else {
                model.brushTiltAdjustDeg = Math.max(-75.0, model.brushTiltAdjustDeg - 5.0);
            }
            recalculateAll();
        });

        findViewById(R.id.btnTiltPlus).setOnClickListener(v -> {
            if (grillTurn()) {
                changeGrillHeight(1);
                return;
            }
            if (stairPostTurn()) return;
            if (straightAngleTurn()) {
                changeStraightAngle(1.0);
                return;
            }
            if (model.shape.isStepStair()) {
                changeHelTilt(5.0);
                return;
            }
            if (doorTurnNow()) {
                changeDoorSize(1);
                return;
            }
            if (skirtTurn()) return;
            if (stairFrameTiltTurn()) {
                changeStairTilt(5.0);
                return;
            }
            ProjectModel.CustomStroke s = activeStroke();
            if (s != null) {
                s.angleOffsetDeg = Math.min(75.0, s.angleOffsetDeg + 5.0);
            } else {
                model.brushTiltAdjustDeg = Math.min(75.0, model.brushTiltAdjustDeg + 5.0);
            }
            recalculateAll();
        });

        findViewById(R.id.btnMinusBar).setOnClickListener(v -> {
            // Con plantilla intercalada las cantidades suben y bajan de 2 en 2 (plantilla 1) o de 3 en 3 (plantilla 2).
            int step = templateStep();
            int min = model.altTemplate != 0 ? 1 : 0;
            if (model.infillCount > min) {
                model.infillCount = Math.max(min, model.infillCount - step);
                tvBarCount.setText(String.valueOf(model.infillCount));
                recalculateAll();
            }
        });

        findViewById(R.id.btnPlusBar).setOnClickListener(v -> {
            int step = templateStep();
            if (model.infillCount < 40) {
                model.infillCount += step;
                tvBarCount.setText(String.valueOf(model.infillCount));
                recalculateAll();

                // Si ya no cabe con la luz libre minima (1 cm, igual que el pincel), los barrotes se
                // pegarian o encimarian y el diseno se veria "engordado": se regresa a la cantidad anterior.
                boolean spacedType = model.infillType == ProjectModel.InfillType.VERTICAL
                        || model.infillType == ProjectModel.InfillType.HORIZONTAL
                        || model.infillType == ProjectModel.InfillType.DIAGONAL
                        || model.infillType == ProjectModel.InfillType.CROSS_HV;
                // En el peldaño de la escalera helicoidal la luz libre minima es 2 cm.
                double minGap = model.shape.isStepStair() ? 2.0 : 1.0;
                if (spacedType && model.infillCount > 1 && model.clearSpacingCm < minGap) {
                    model.infillCount = Math.max(1, model.infillCount - step);
                    tvBarCount.setText(String.valueOf(model.infillCount));
                    recalculateAll();
                    Toast.makeText(this, model.shape.isStepStair()
                                    ? "Ya no caben más barrotes: la luz libre mínima en el peldaño es 2 cm"
                                    : "Ya no caben más barrotes: la luz libre mínima es 1 cm",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

        findViewById(R.id.btnMinusSecond).setOnClickListener(v -> {
            int step = templateStep();
            int min = model.altTemplate != 0 ? 1 : 0;
            if (model.secondCount > min) {
                model.secondCount = Math.max(min, model.secondCount - step);
                tvSecondCount.setText(String.valueOf(model.secondCount));
                cbSecondDirection.setChecked(true);
                recalculateAll();
            }
        });

        findViewById(R.id.btnPlusSecond).setOnClickListener(v -> {
            int step = templateStep();
            if (model.secondCount < 40) {
                model.secondCount += step;
                tvSecondCount.setText(String.valueOf(model.secondCount));
                cbSecondDirection.setChecked(true);
                recalculateAll();

                // Igual que en Sentido 1: si ya no cabe con 1 cm de luz libre, se regresa a la cantidad anterior.
                boolean gridType = model.infillType == ProjectModel.InfillType.VERTICAL
                        || model.infillType == ProjectModel.InfillType.HORIZONTAL
                        || model.infillType == ProjectModel.InfillType.CROSS_HV;
                double minGap2 = model.shape.isStepStair() ? 2.0 : 1.0;
                if (gridType && model.secondCount > 1 && model.clearSpacingSecondCm > 0.0
                        && model.clearSpacingSecondCm < minGap2) {
                    model.secondCount = Math.max(1, model.secondCount - step);
                    tvSecondCount.setText(String.valueOf(model.secondCount));
                    recalculateAll();
                    Toast.makeText(this, model.shape.isStepStair()
                                    ? "Ya no caben más barrotes en Sentido 2: la luz libre mínima en el peldaño es 2 cm"
                                    : "Ya no caben más barrotes en Sentido 2: la luz libre mínima es 1 cm",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

        btnPostMode.setOnClickListener(v -> {
            model.brushPostMode = (model.brushPostMode + 1) % (model.shape.isStair() ? 4 : 3);
            if (!workshop3DView.isBrushMode()) enableBrush(true);
            else recalculateAll();
            String msg = model.brushPostMode == 0
                    ? "Postes largos (de pared a pared). Dibuja un trazo para definir orientación y distribución."
                    : (model.brushPostMode == 1
                    ? "Postes cortos: dibuja uno para definir orientación y distribución; el tamaño se ajusta con - / +."
                    : (model.brushPostMode == 2
                    ? "Cortos intercalados con largos: dibuja uno; el tamaño de los cortos se ajusta con - / +."
                    : "Postes de anclaje (verticales, con placa abajo): dibuja un trazo y sube o baja la cantidad con - / + de Grupo; quedan repartidos parejo."));
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        });

        btnBrushAlt.setOnClickListener(v -> {
            model.brushAltOn = !model.brushAltOn;
            if (!workshop3DView.isBrushMode()) enableBrush(true);
            else recalculateAll();
            if (model.brushAltOn) {
                Toast.makeText(this,
                        "Pincel intercalado: a cada lado del poste se dibuja el material alterno. "
                                + "Su medida y calibre se eligen en el bloque 3 (Material alterno); por defecto es el tipo contrario.",
                        Toast.LENGTH_LONG).show();
            }
        });

        btnPostMinus.setOnClickListener(v -> changePostCount(-1));
        btnPostPlus.setOnClickListener(v -> changePostCount(1));
        cbPostOther.setOnCheckedChangeListener((b, c) -> {
            llPostMat.setVisibility(c ? View.VISIBLE : View.GONE);
            recalculateAll();
        });
        etPostPrice.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(android.text.Editable e) {
                if (!syncingInputs) recalculateAll();
            }
        });
        btnSoleraMinus.setOnClickListener(v -> changeSoleraDist(-1));
        btnSoleraPlus.setOnClickListener(v -> changeSoleraDist(1));
        btnShortMinus.setOnClickListener(v -> changeShortLen(-1));
        btnShortPlus.setOnClickListener(v -> changeShortLen(1));

        cbOuterMeasure.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbMitreCut.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbSecondDirection.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbShowCenterHub.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbHelInverted.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbHelLink.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbHelRail.setOnCheckedChangeListener((b, c) -> recalculateAll());
        // ---- Artefactos / aditamentos ----
        findViewById(R.id.btnHingeMinus).setOnClickListener(v -> {
            if (model.hwHingeCount > 1) {
                model.hwHingeCount--;
                recalculateAll();
            }
        });
        findViewById(R.id.btnHingePlus).setOnClickListener(v -> {
            if (model.hwHingeCount < 6) {
                model.hwHingeCount++;
                recalculateAll();
                Hardware.Data hd = model.hwData;
                if (hd != null && hd.hinge != null && hd.hingeCount < model.hwHingeCount) {
                    model.hwHingeCount = hd.hingeCount;
                    recalculateAll();
                    Toast.makeText(this, "Ya no caben más bisagras en ese lado", Toast.LENGTH_SHORT).show();
                }
                // Puertas de la escalera: lo mismo con la puerta mas chica.
                int fit = Integer.MAX_VALUE;
                for (StairDoor.Door sdd : StairDoor.of(model)) if (sdd.hinge != null) fit = Math.min(fit, sdd.hingeCount);
                if (hd == null && fit < model.hwHingeCount) {
                    model.hwHingeCount = fit;
                    recalculateAll();
                    Toast.makeText(this, "Ya no caben más bisagras en la puerta", Toast.LENGTH_SHORT).show();
                }
            }
        });
        findViewById(R.id.btnHingeMarMinus).setOnClickListener(v -> {
            Hardware.Data hd = model.hwData;
            double cur = (hd != null && hd.hinge != null) ? hd.hingeMargin : stairDoorHingeMargin();
            model.hwHingeMarginCm = Math.max(0.0, Math.ceil(cur / 5.0) * 5.0 - 5.0);
            recalculateAll();
        });
        findViewById(R.id.btnHingeMarPlus).setOnClickListener(v -> {
            Hardware.Data hd = model.hwData;
            double cur = (hd != null && hd.hinge != null) ? hd.hingeMargin : stairDoorHingeMargin();
            model.hwHingeMarginCm = Math.floor(cur / 5.0) * 5.0 + 5.0;
            recalculateAll();
            hd = model.hwData;
            StairDoor.Door sdm = StairDoor.of(model).isEmpty() ? null : StairDoor.of(model).get(0);
            if (hd == null && sdm != null && sdm.hinge != null && sdm.hingeMargin < model.hwHingeMarginCm - 0.01) {
                model.hwHingeMarginCm = sdm.hingeMargin;
                Toast.makeText(this, "Las bisagras ya llegaron al centro de la orilla de la puerta", Toast.LENGTH_SHORT).show();
            }
            if (hd != null && hd.hinge != null && hd.hingeMargin < model.hwHingeMarginCm - 0.01) {
                model.hwHingeMarginCm = hd.hingeMargin;
                Toast.makeText(this, "Las bisagras ya llegaron al centro del lado", Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.btnLockMinus).setOnClickListener(v -> {
            Hardware.Data hd = model.hwData;
            double cur = (hd != null && hd.lock != null) ? hd.lockY - hd.floorY : stairDoorLockHeight();
            model.hwLockHeightCm = Math.max(0.0, Math.ceil(cur / 5.0) * 5.0 - 5.0);
            recalculateAll();
        });
        // Cubo: parrilla elevadiza con manivela.
        cbGrill.setOnCheckedChangeListener((b, c) -> {
            if (syncingInputs) return;
            recalculateAll();
            if (c) {
                Toast.makeText(this, "Parrilla elevadiza: gira la vista 3D para verla desde arriba y manejarla con los "
                        + "botones de abajo de la vista, o usa los botones de este bloque.", Toast.LENGTH_LONG).show();
            }
        });
        findViewById(R.id.btnGrillHMinus).setOnClickListener(v -> changeGrillHeight(-1));
        findViewById(R.id.btnGrillHPlus).setOnClickListener(v -> changeGrillHeight(1));
        findViewById(R.id.btnGrillBarsMinus).setOnClickListener(v -> changeGrillBars(-1));
        findViewById(R.id.btnGrillBarsPlus).setOnClickListener(v -> changeGrillBars(1));
        findViewById(R.id.btnGrillPostMinus).setOnClickListener(v -> changeGrillPost(-1));
        findViewById(R.id.btnGrillPostPlus).setOnClickListener(v -> changeGrillPost(1));
        // Al girar la vista para ver (o dejar de ver) la parrilla desde arriba, los botones cambian de tarea.
        workshop3DView.setOnViewChanged(this::syncStrokeControls);

        findViewById(R.id.btnLockPlus).setOnClickListener(v -> {
            Hardware.Data hd = model.hwData;
            double cur = (hd != null && hd.lock != null) ? hd.lockY - hd.floorY : stairDoorLockHeight();
            model.hwLockHeightCm = Math.floor(cur / 5.0) * 5.0 + 5.0;
            recalculateAll();
        });
        // Al soltar en la vista 3D: se pega al lado mas cercano (la chapa ademas toma la altura donde se solto).
        workshop3DView.setOnHardwareDrop((lock, x, y) -> {
            int side = Hardware.nearestSide(model, x, y, lock);
            if (DoorLeaves.on(model)) {
                // Puertas: con una, las bisagras van del lado donde se suelten (la chapa, del otro); con dos, la chapa
                // va en la hoja donde se suelte (las bisagras quedan una a cada lado).
                int lr = x < 0.0 ? 0 : 1;
                Hardware.Data hd = model.hwData;
                if (lock) {
                    model.hwLockSide = lr;
                    if (hd != null) model.hwLockHeightCm = Math.max(0.0, Math.round(y - hd.floorRef));
                } else if (DoorLeaves.count(model) == 1) {
                    model.hwHingeSide = lr;
                }
                recalculateAll();
                boolean two = DoorLeaves.count(model) == 2;
                Toast.makeText(this, lock ? (two ? "Chapa en la hoja " + (lr == 0 ? "izquierda" : "derecha") : "Chapa a "
                                + Math.round(model.hwLockHeightCm) + " cm del piso")
                                : (two ? "Con 2 puertas las bisagras van una de cada lado"
                                : "Bisagras del lado " + Hardware.SIDE_NAMES[lr]),
                        Toast.LENGTH_SHORT).show();
                return;
            }
            if (lock) {
                model.hwLockSide = side;
                Hardware.Data hd = model.hwData;
                if (hd != null) model.hwLockHeightCm = Math.max(0.0, Math.round(y - hd.floorRef));
            } else {
                model.hwHingeSide = side;
            }
            recalculateAll();
            Toast.makeText(this, (lock ? "Chapa" : "Bisagras") + " en el lado " + Hardware.SIDE_NAMES[side],
                    Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnHelMidMinus).setOnClickListener(v -> {
            HelicalRail.Data rd = model.helRailData;
            int cur = (rd != null && rd.railOn) ? rd.midPosts : model.helMidPosts;
            if (cur > 0) {
                model.helMidPosts = cur - 1;
                recalculateAll();
            }
        });
        findViewById(R.id.btnHelMidPlus).setOnClickListener(v -> {
            HelicalRail.Data rd = model.helRailData;
            int cur = (rd != null && rd.railOn) ? rd.midPosts : model.helMidPosts;
            model.helMidPosts = cur + 1;
            recalculateAll();
            rd = model.helRailData;
            if (rd != null && rd.railOn && rd.midPosts < model.helMidPosts) {
                model.helMidPosts = rd.midPosts;
                recalculateAll();
                Toast.makeText(this, "Ya no caben más postes: deben quedar al menos 5 cm libres entre poste y poste",
                        Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.btnHelBarsMinus).setOnClickListener(v -> {
            if (model.helRailBars > 0) {
                model.helRailBars--;
                recalculateAll();
            }
        });
        findViewById(R.id.btnHelBarsPlus).setOnClickListener(v -> {
            HelicalRail.Data rd = model.helRailData;
            if (model.helRailBars >= 10 || (rd != null && rd.railOn && rd.barRows < model.helRailBars)) {
                Toast.makeText(this, "Ya no caben más barandas entre el pasamanos y los escalones", Toast.LENGTH_SHORT).show();
                return;
            }
            model.helRailBars++;
            recalculateAll();
            rd = model.helRailData;
            if (rd != null && rd.railOn && rd.barRows < model.helRailBars) {
                model.helRailBars = rd.barRows;
                recalculateAll();
                Toast.makeText(this, "Ya no caben más barandas entre el pasamanos y los escalones", Toast.LENGTH_SHORT).show();
            }
        });

        Button btnRecalc = findViewById(R.id.btnRecalculate);
        btnRecalc.setOnClickListener(v -> recalculateAll());

        findViewById(R.id.btnSettings).setOnClickListener(v -> showSettingsDialog());
        findViewById(R.id.btnPdfBasic).setOnClickListener(v -> exportBasicOnly());
        findViewById(R.id.btnPdfWorkshop).setOnClickListener(v -> exportAndSharePdf(true));

        // Gestor de proyectos
        findViewById(R.id.btnProjectNew).setOnClickListener(v -> newProjectDialog(null));
        findViewById(R.id.btnProjectPick).setOnClickListener(v -> pickProjectDialog("Elegir proyecto para trabajar", p -> {
            ProjectStore.setActive(this, p);
            refreshActiveProject();
            Toast.makeText(this, "Proyecto activo: " + p.name, Toast.LENGTH_SHORT).show();
        }));
        findViewById(R.id.btnDesignSave).setOnClickListener(v -> saveDesignToProject());
        findViewById(R.id.btnProjectExport).setOnClickListener(v ->
                pickProjectDialog("PDFs del proyecto (Taller + Cliente)", this::exportProjectPdfs));
    }

    /** Texto y color del boton de zoom segun este encendido o apagado. */
    private void syncZoomButton() {
        boolean on = workshop3DView.isZoomMode();
        btnZoom3D.setText(on ? "🔍 Zoom: ON" : "🔍 Zoom");
        btnZoom3D.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.parseColor(on ? "#0EA5E9" : "#334155")));
    }

    /** Escalera helicoidal: inclina los barrotes de los peldaños (de 5 en 5, hasta 75°). */
    /**
     * Escalera recta: mientras el peldaño no tenga relleno, el boton de inclinacion es el de la escalera (17° a 45°);
     * en cuanto se elige el relleno de los peldaños, pasa a inclinar los barrotes (el material en turno).
     */
    /** Escalera recta con el pincel encendido y un grupo de postes verticales en turno: −/+ son de ese grupo. */
    private boolean stairPostTurn() {
        if (!model.shape.isStraightStair()) return false;
        boolean picked = pickTurn() && (pickSel == Workshop3DView.P_VPOST || pickSel == Workshop3DView.P_HPOST);
        if (!workshop3DView.isBrushMode() && !picked) return false;
        ProjectModel.CustomStroke s = activeStroke();
        return s != null && (s.cubeFace == StraightStair.STROKE_VPOST || s.cubeFace == StraightStair.STROKE_HPOST);
    }

    /** Escalera recta: hay postes con placa (de anclaje, verticales u horizontales del pincel). */
    private boolean straightHasFloorPosts() {
        if (!model.shape.isStraightStair()) return false;
        int lay = model.shape.straightLayout();
        if (model.stairAnchorSide > 0 && lay != 1 && lay != 3) return true;
        return hasStairStroke(StraightStair.STROKE_VPOST) || hasStairStroke(StraightStair.STROKE_HPOST);
    }

    private boolean hasStairStroke(int kind) {
        for (ProjectModel.CustomStroke st : model.customStrokes) {
            if (st.cubeFace == kind) return true;
        }
        return false;
    }

    /** Opciones de los postes de anclaje: por lado (zancas a los lados) o bajo la zanca central. */
    private Boolean anchorCentralShown = null;
    private boolean anchorCentral = false;

    private void setAnchorSideOptions(boolean central) {
        anchorCentral = central;
        if (anchorCentralShown != null && anchorCentralShown == central) return;
        anchorCentralShown = central;
        int pos = Math.max(0, spStairAnchorSide.getSelectedItemPosition());
        boolean prev = syncingInputs;
        syncingInputs = true;
        spStairAnchorSide.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, central
                ? new String[]{"Sin postes de anclaje", "Bajo la zanca central"}
                : new String[]{"Sin postes de anclaje", "Del lado izquierdo", "Del lado derecho", "De los dos lados"}));
        spStairAnchorSide.setSelection(central ? (pos > 0 ? 1 : 0) : (pos > 0 ? (pos == 1 && model.stairAnchorSide == 3 ? 3 : pos) : 0));
        syncingInputs = prev;
    }

    /** Tipos de pasamanos: en la escalera recta no hay pasamanos en espiral (el primero es el recto inclinado). */
    private Boolean handStylesStraight = null;

    private void setHandStyles(boolean straight) {
        if (handStylesStraight != null && handStylesStraight == straight) return;
        handStylesStraight = straight;
        int pos = Math.max(0, spHelHandStyle.getSelectedItemPosition());
        boolean prev = syncingInputs;
        syncingInputs = true;
        spHelHandStyle.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                straight ? StraightStair.HAND_STYLES : HelicalRail.HAND_STYLES));
        spHelHandStyle.setSelection(pos);
        syncingInputs = prev;
    }

    /** Escalera recta: pasamanos en la escalera (0 = sin, 1 = de un lado, 2 = uno de cada lado). */
    private int stairRailCount() {
        if (!model.helRailOn) return 0;
        return model.stairRailSide == 3 ? 2 : 1;
    }

    /** Boton de cantidad del pasamanos: 0, 1 (del lado que se arrastre) o 2 (uno de cada lado, mismo diseño). */
    private void changeStairRailCount(int dir) {
        int next = stairRailCount() + dir;
        if (next > 2) {
            Toast.makeText(this, "Ya hay un pasamanos de cada lado (máximo 2)", Toast.LENGTH_SHORT).show();
            return;
        }
        if (next < 0) return;
        if (next == 0) {
            cbHelRail.setChecked(false);
        } else {
            model.stairRailSide = next == 2 ? 3 : (lastRailSingle == 1 ? 1 : 2);
            if (!cbHelRail.isChecked()) cbHelRail.setChecked(true);
        }
        stairRailPicked = true;
        recalculateAll();
    }

    private int lastRailSingle = 2;

    /** Escalera recta: los botones de cantidad son del pasamanos (pantalla inicial, o despues de tocarlo). */
    private boolean railTurn() {
        if (!model.shape.isStraightStair() || workshop3DView.isBrushMode() || workshop3DView.isDeletePostMode()) return false;
        if (pickSel != 0) return pickSel == Workshop3DView.P_HAND;
        return stairRailPicked || model.infillType == ProjectModel.InfillType.NONE;
    }

    // ------------------------------------------------------------------
    // Escaleras: piezas que se tocan en la vista (elegir, cantidades, pincel en el peldaño y menu rapido)
    // ------------------------------------------------------------------

    /** Hay una pieza de la escalera elegida y los botones de cantidad son de ella. */
    private boolean pickTurn() {
        return pickSel != 0 && model.shape.isStepStair() && !workshop3DView.isBrushMode()
                && !workshop3DView.isDeletePostMode();
    }

    private void clearPick() {
        pickSel = 0;
        pickSelAux = 0;
        workshop3DView.setHighlight(null);
    }

    /** Toque (o doble toque) sobre una pieza de la escalera. */
    private void onStairPick(int kind, int aux, boolean dbl) {
        if (kind == 0) {
            clearPick();
            syncStrokeControls();
            return;
        }
        // Pasamanos o barandal (tambien "Sin pasamanos"): se ofrece agregar puerta (en el menu de dos toques).
        boolean railPiece = kind == Workshop3DView.P_HAND || kind == Workshop3DView.P_BAR || kind == Workshop3DView.P_RPOST;
        if (railPiece && !dbl && pickSel != kind && StairDoor.of(model).isEmpty()) {
            Toast.makeText(this, "Dos toques en el pasamanos: puedes agregar una puerta al inicio y/o arriba de la escalera",
                    Toast.LENGTH_SHORT).show();
        }
        // Se elige la pieza: se resalta (todas las que cambian juntas) y los botones de cantidad son de ella.
        pickSel = kind;
        pickSelAux = aux;
        stairRailPicked = false;
        if ((kind == Workshop3DView.P_VPOST || kind == Workshop3DView.P_HPOST) && aux < model.customStrokes.size()) {
            model.activeStrokeIndex = aux;
        }
        workshop3DView.setHighlight(highlightFor(kind, aux));
        syncStrokeControls();
        if (dbl) openQuickMenu(kind);
    }

    /** Lo que se resalta al elegir una pieza. */
    private int[][] highlightFor(int kind, int aux) {
        switch (kind) {
            case Workshop3DView.P_STEP:
            case Workshop3DView.P_INFILL:
                // Los barrotes cambian en todos los peldaños.
                return new int[][]{{Workshop3DView.P_INFILL, -1}, {Workshop3DView.P_STEP, aux}};
            case Workshop3DView.P_ANCHOR:
            case Workshop3DView.P_PLATE:
                return new int[][]{{Workshop3DView.P_ANCHOR, aux}, {Workshop3DView.P_PLATE, aux}};
            case Workshop3DView.P_VPOST:
            case Workshop3DView.P_HPOST:
                return new int[][]{{kind, aux}};
            case Workshop3DView.P_DOOR:
            case Workshop3DView.P_DHINGE:
            case Workshop3DView.P_DLOCK:
                // Puerta de la escalera: solo esa puerta (su marco con el relleno, sus bisagras o su chapa).
                return new int[][]{{kind, aux}};
            case Workshop3DView.P_STRINGER:
            case Workshop3DView.P_TRI:
                // Las zancas toman la misma informacion (las dos), con sus triangulos.
                return new int[][]{{Workshop3DView.P_STRINGER, -1}, {Workshop3DView.P_TRI, -1}};
            default:
                return new int[][]{{kind, -1}};
        }
    }

    /** La pieza elegida tiene cantidad (botones - / +). */
    private boolean pickHasCount() {
        switch (pickSel) {
            case Workshop3DView.P_RPOST:
            case Workshop3DView.P_BAR:
            case Workshop3DView.P_ANCHOR:
            case Workshop3DView.P_PLATE:
            case Workshop3DView.P_VPOST:
            case Workshop3DView.P_HPOST:
            case Workshop3DView.P_STEP:
            case Workshop3DView.P_INFILL:
                return true;
            case Workshop3DView.P_DOOR:
                return true; // postes del relleno de la puerta
            case Workshop3DView.P_DHINGE:
                return model.hwHingeType > 0; // bisagras de la puerta
            case Workshop3DView.P_HAND:
                return model.shape.isStraightStair();
            default:
                return false;
        }
    }

    /** Botones de cantidad con una pieza elegida; false = que sigan lo de siempre (barrotes o grupo del pincel). */
    private boolean pickCount(int dir) {
        if (!pickTurn()) return false;
        switch (pickSel) {
            case Workshop3DView.P_RPOST:
                if (model.straightData != null && model.straightData.central()) {
                    Toast.makeText(this, "Con la zanca central los postes del barandal van solo en los peldaños",
                            Toast.LENGTH_SHORT).show();
                    return true;
                }
                if (dir > 0 && model.shape.isStraightStair() && model.helMidPosts >= 6) {
                    Toast.makeText(this, "Ya no caben más postes entre peldaños", Toast.LENGTH_SHORT).show();
                    return true;
                }
                findViewById(dir > 0 ? R.id.btnHelMidPlus : R.id.btnHelMidMinus).performClick();
                return true;
            case Workshop3DView.P_BAR:
                findViewById(dir > 0 ? R.id.btnHelBarsPlus : R.id.btnHelBarsMinus).performClick();
                return true;
            case Workshop3DView.P_HAND:
                if (model.shape.isStraightStair()) changeStairRailCount(dir);
                return true;
            case Workshop3DView.P_ANCHOR:
            case Workshop3DView.P_PLATE:
                changeAnchorSide(pickSelAux - 2, dir);
                return true;
            case Workshop3DView.P_VPOST:
            case Workshop3DView.P_HPOST:
                if (pickSelAux < model.customStrokes.size()) model.activeStrokeIndex = pickSelAux;
                return false; // grupo del pincel en turno
            case Workshop3DView.P_STEP:
            case Workshop3DView.P_INFILL:
                return false; // barrotes de los peldaños
            case Workshop3DView.P_DOOR:
                changeStairDoorBars(dir);
                return true;
            case Workshop3DView.P_DHINGE:
                findViewById(dir > 0 ? R.id.btnHingePlus : R.id.btnHingeMinus).performClick();
                return true;
            default:
                return true;
        }
    }

    // ------------------------------------------------------------------
    // Modo radial: pieza del centro (tubo o aro de PTR rolado)
    // ------------------------------------------------------------------

    /** Pone en la lista solo tubo redondo (1) o solo PTR (2), con lo ultimo que se habia elegido de ese tipo. */
    private void useHubCats(int kind) {
        if (hubPicker == null) return;
        if (hubCatsKind == 1) hubTubeSel = new int[]{hubPicker.typeIdx, hubPicker.sizeIdx, hubPicker.gaugeIdx};
        if (hubCatsKind == 2) hubPtrSel = new int[]{hubPicker.typeIdx, hubPicker.sizeIdx, hubPicker.gaugeIdx};
        List<MaterialCatalog.Category> cats = new ArrayList<>();
        for (MaterialCatalog.Category ct : MaterialCatalog.CATEGORIES) {
            if (ct.legacy || ct.sizes.isEmpty()) continue;
            MaterialCatalog.Size z = ct.sizes.get(0);
            boolean ptr = !z.round && !z.solera && !z.angle && !z.channel;
            if (kind == 1 ? z.round : ptr) cats.add(ct);
        }
        if (cats.isEmpty()) return;
        int[] sel = kind == 1 ? hubTubeSel : hubPtrSel;
        if (sel == null) {
            // Por defecto: tubo mecanico de 2" cal. 14, o PTR cuadrado de 1" cal. 14.
            MaterialCatalog.Category c0 = cats.get(0);
            int si = Math.max(0, MaterialCatalog.sizeIndex(c0, kind == 1 ? "2\"" : "1\" x 1\""));
            int gi = Math.max(0, MaterialCatalog.gaugeIndexStartingWith(c0.sizes.get(si), "Cal. 14"));
            sel = new int[]{0, si, gi};
        }
        boolean prev = syncingInputs;
        syncingInputs = true;
        hubPicker.useCats(cats, Math.min(sel[0], cats.size() - 1), sel[1], sel[2]);
        hubPicker.refreshWide();
        syncingInputs = prev;
        hubCatsKind = kind;
    }

    /** Puertas del marco rectangular: cuantas y el material de su marco (solo se ve en el cuadrado / rectangular). */
    private void readDoors() {
        boolean rect = model.shape == ProjectModel.ShapeType.RECTANGLE;
        int n = rect ? Math.max(0, Math.min(2, spDoorCount.getSelectedItemPosition())) : 0;
        model.doorCount = n;
        MaterialCatalog.Size dz = doorPicker.size();
        model.doorProfileName = dz.profileName;
        model.doorDesc = dz.pdfDesc;
        model.doorSideAIn = dz.sideAIn;
        model.doorSideBIn = dz.sideBIn;
        model.doorRound = dz.round;
        model.doorGauge = doorPicker.gaugeText();
        model.doorEdgeOn = !doorPicker.wide();
        model.doorPrice = Math.max(0.0, parseDouble(etDoorPrice, 0.0));
        llDoorBlock.setVisibility(rect ? View.VISIBLE : View.GONE);
        // Escaleras: el material del marco de sus puertas es el mismo de las puertas del marco rectangular.
        boolean stairDoors = model.shape.isStepStair() && (model.stairDoorBottom || model.stairDoorTop);
        llDoorMat.setVisibility(n > 0 || stairDoors ? View.VISIBLE : View.GONE);
        doorPicker.refreshWide();
    }

    /** Lee la pieza del centro y muestra solo lo que sirve (con barrotes en modo radial). */
    private void readHubPiece() {
        int kind = Math.max(0, spHubPiece.getSelectedItemPosition());
        if (kind > 0 && kind != hubCatsKind) useHubCats(kind);
        model.hubPieceType = kind;
        MaterialCatalog.Size hz = hubPicker.size();
        model.hubProfileName = kind == 2 ? "PTR rolado " + hz.profileName : hz.profileName;
        model.hubDesc = hz.pdfDesc;
        model.hubSideAIn = hz.sideAIn;
        model.hubSideBIn = hz.sideBIn;
        model.hubGauge = hubPicker.gaugeText();
        model.hubWallMm = hubPicker.gauge().mm;
        model.hubWide = hubPicker.wide();
        model.hubRingDiamCm = Math.max(1.0, LocalizationHelper.toCmFromInput(parseDouble(etHubRingDiam, 20.0),
                model.unitSystem));
        model.hubPrice = Math.max(0.0, parseDouble(etHubPrice, 0.0));
        boolean radial = model.infillType == ProjectModel.InfillType.PIZZA_RADIAL
                && !model.shape.isStepStair() && !model.shape.isCube();
        llHubBlock.setVisibility(radial ? View.VISIBLE : View.GONE);
        llHubMat.setVisibility(kind > 0 ? View.VISIBLE : View.GONE);
        etHubRingDiam.setVisibility(kind == 2 ? View.VISIBLE : View.GONE);
        hubPicker.refreshWide();
    }

    // ------------------------------------------------------------------
    // Demas plantillas (marcos, barandales y cubo): tocar una pieza la elige (se resalta y los botones de cantidad
    // son de ella) y dos toques abren el menu rapido con sus casillas. Las escaleras siguen igual (onStairPick).
    // ------------------------------------------------------------------

    /** Toque en la vista: escaleras como siempre; las demas plantillas, con sus propias piezas. */
    private void onViewPick(int kind, int aux, boolean dbl) {
        if (model.shape.isStepStair()) {
            onStairPick(kind, aux, dbl);
            return;
        }
        onFramePick(kind, aux, dbl);
    }

    /** Hay una pieza elegida en una plantilla que no es escalera. */
    private boolean framePickTurn() {
        return pickSel >= Workshop3DView.G_FRAME && !model.shape.isStepStair() && !workshop3DView.isBrushMode()
                && !workshop3DView.isDeletePostMode();
    }

    /** La pieza elegida es un grupo del pincel (sus botones son los del grupo, como siempre). */
    private boolean frameStrokePick() {
        return pickSel == Workshop3DView.G_STROKE || (pickSel == Workshop3DView.G_ANCHOR && pickSelAux > 0);
    }

    private void onFramePick(int kind, int aux, boolean dbl) {
        if (kind < Workshop3DView.G_FRAME) {
            clearPick();
            syncStrokeControls();
            return;
        }
        pickSel = kind;
        pickSelAux = aux;
        int n = model.customStrokes.size();
        if (kind == Workshop3DView.G_STROKE && aux < n) model.activeStrokeIndex = aux;
        if (kind == Workshop3DView.G_ANCHOR && aux > 0 && aux - 1 < n) model.activeStrokeIndex = aux - 1;
        workshop3DView.setHighlight(frameHighlight(kind, aux));
        syncStrokeControls();
        if (dbl) openFrameMenu(kind, aux);
    }

    /** Lo que se resalta: la pieza y todas las que cambian junto con ella. */
    private int[][] frameHighlight(int kind, int aux) {
        switch (kind) {
            case Workshop3DView.G_STROKE:
                return new int[][]{{kind, aux}};
            case Workshop3DView.G_ANCHOR:
            case Workshop3DView.G_PLATE:
                if (kind == Workshop3DView.G_ANCHOR && aux > 0) return new int[][]{{kind, aux}};
                return new int[][]{{Workshop3DView.G_ANCHOR, 0}, {Workshop3DView.G_PLATE, -1}};
            case Workshop3DView.G_FRAME:
            case Workshop3DView.G_DOOR:
                // Cubo: el marco de arriba / abajo y el de la puerta son un solo grupo (el mismo material).
                if (model.shape.isCube()) return new int[][]{{Workshop3DView.G_FRAME, -1}, {Workshop3DView.G_DOOR, -1}};
                return new int[][]{{kind, -1}};
            case Workshop3DView.G_POST:
            case Workshop3DView.G_LEG:
                // Postes de las esquinas y patas: piezas distintas, cada una se resalta sola.
                return new int[][]{{kind, -1}};
            default:
                return new int[][]{{kind, -1}};
        }
    }

    /** La pieza elegida tiene cantidad (botones - / +). */
    private boolean frameHasCount() {
        switch (pickSel) {
            case Workshop3DView.G_INFILL:
                return !model.shape.isCube() && model.infillType != ProjectModel.InfillType.NONE
                        && model.infillType != ProjectModel.InfillType.CUSTOM_BRUSH;
            case Workshop3DView.G_ANCHOR:
            case Workshop3DView.G_PLATE:
                return model.shape.isStair();
            case Workshop3DView.G_HINGE:
            case Workshop3DView.G_GRILL:
                return true;
            case Workshop3DView.G_DOOR:
                // Marco rectangular: cuantas puertas (1 o 2).
                return !model.shape.isCube();
            default:
                return false;
        }
    }

    /** Botones de cantidad con una pieza elegida (no escalera); false = que sigan lo de siempre. */
    private boolean framePickCount(int dir) {
        if (!framePickTurn()) return false;
        int n = model.customStrokes.size();
        switch (pickSel) {
            case Workshop3DView.G_STROKE:
                if (pickSelAux < n) model.activeStrokeIndex = pickSelAux;
                return false;
            case Workshop3DView.G_ANCHOR:
                if (pickSelAux > 0) {
                    if (pickSelAux - 1 < n) model.activeStrokeIndex = pickSelAux - 1;
                    return false;
                }
                if (model.shape.isStair()) changePostCount(dir);
                return true;
            case Workshop3DView.G_PLATE:
                if (model.shape.isStair()) changePostCount(dir);
                return true;
            case Workshop3DView.G_INFILL:
                if (frameHasCount()) findViewById(dir > 0 ? R.id.btnPlusBar : R.id.btnMinusBar).performClick();
                return true;
            case Workshop3DView.G_HINGE:
                findViewById(dir > 0 ? R.id.btnHingePlus : R.id.btnHingeMinus).performClick();
                return true;
            case Workshop3DView.G_GRILL:
                changeGrillBars(dir);
                return true;
            case Workshop3DView.G_DOOR:
                if (!model.shape.isCube()) {
                    int next = Math.max(1, Math.min(2, model.doorCount + dir));
                    if (next == model.doorCount) {
                        Toast.makeText(this, dir > 0 ? "Máximo 2 puertas (una abre a cada lado)"
                                : "Para quitar la puerta elige \"Sin puerta\" en el menú del marco", Toast.LENGTH_SHORT).show();
                    } else {
                        spDoorCount.setSelection(next);
                    }
                }
                return true;
            default:
                return true;
        }
    }

    /** Nombre de la pieza elegida para el renglon de cantidad (null = el de siempre). */
    private String frameLabel() {
        switch (pickSel) {
            case Workshop3DView.G_FRAME: return "Marco (2 toques = menú):";
            case Workshop3DView.G_INFILL:
                return frameHasCount() ? "Relleno de la plantilla (Sentido 1):" : "Relleno (2 toques = menú):";
            case Workshop3DView.G_ANCHOR:
            case Workshop3DView.G_PLATE:
                return pickSelAux > 0 && pickSel == Workshop3DView.G_ANCHOR ? null
                        : model.shape.isStair() ? "Postes de anclaje (con los 2 de los extremos):"
                        : "Postes y placas (2 toques = menú):";
            case Workshop3DView.G_HINGE: return "Bisagras (en espejo):";
            case Workshop3DView.G_LOCK: return "Chapa (2 toques = menú):";
            case Workshop3DView.G_DOOR:
                if (!model.shape.isCube()) return "Puertas (2 toques = menú):";
                return doorTurnNow() ? null : "Puerta (2 toques = menú):";
            case Workshop3DView.G_POST: return "Postes de las esquinas (2 toques = menú):";
            case Workshop3DView.G_LEG: return "Patas (2 toques = menú):";
            case Workshop3DView.G_GRILL: return "Varillas de la parrilla:";
            case Workshop3DView.G_HUB: return "Pieza del centro (2 toques = menú):";
            default: return null;
        }
    }

    private String frameCountText() {
        switch (pickSel) {
            case Workshop3DView.G_INFILL: return String.valueOf(model.infillCount);
            case Workshop3DView.G_ANCHOR:
            case Workshop3DView.G_PLATE: return String.valueOf(model.anchorPostsN);
            case Workshop3DView.G_HINGE: {
                Hardware.Data hd = model.hwData;
                return String.valueOf(hd != null && hd.hinge != null ? hd.hingeCount : model.hwHingeCount);
            }
            case Workshop3DView.G_GRILL: {
                CubeBox.Grill g = model.cubeData != null ? model.cubeData.grill : null;
                return String.valueOf(g != null ? g.bars : model.cubeGrillBars);
            }
            case Workshop3DView.G_DOOR:
                return model.shape.isCube() ? null : String.valueOf(model.doorCount);
            default: return null;
        }
    }

    /** Vista de un campo de la pantalla por su id (null si no existe). */
    private View vw(int id) {
        return findViewById(id);
    }

    /** Renglon (padre) de un boton o texto de la pantalla. */
    private View rowOf(int id) {
        View v = findViewById(id);
        return v != null && v.getParent() instanceof View ? (View) v.getParent() : null;
    }

    /** Dos toques sobre una pieza (no escalera): abre abajo su menu con las casillas que le tocan. */
    private void openFrameMenu(int kind, int aux) {
        if (quickDialog != null) return;
        List<View> v = new ArrayList<>();
        String title;
        Runnable onClose = null;
        switch (kind) {
            case Workshop3DView.G_DOOR:
                if (!model.shape.isCube()) {
                    // Hoja de la puerta del marco rectangular: una o dos puertas, su marco, bisagras, chapa y relleno.
                    title = DoorLeaves.count(model) == 2 ? "Puertas (2 hojas)" : "Puerta";
                    v.add(llDoorBlock);
                    addHingeViews(v);
                    v.add(llLockBlock);
                    addInfillViews(v);
                    beginInfillEdit();
                    onClose = this::endInfillEdit;
                    break;
                }
                // (cubo: sigue abajo, como el marco)
            case Workshop3DView.G_FRAME:
                title = kind == Workshop3DView.G_DOOR ? "Puerta y su marco" : "Marco";
                v.add(llSizeRow);
                v.add(llMeasureRow);
                v.add(spFrameMaterial);
                v.add(spFrameProfile);
                v.add(spFrameGauge);
                v.add(etFrameGauge);
                v.add(etFrameStockLen);
                v.add(etFrameStockPrice);
                v.add(vw(R.id.llPaintFrame));
                if (kind == Workshop3DView.G_DOOR) {
                    addHingeViews(v);
                    v.add(llLockBlock);
                }
                // Marco cuadrado / rectangular: aqui se agregan las puertas (1 o 2) y el material de su marco.
                if (model.shape == ProjectModel.ShapeType.RECTANGLE) v.add(llDoorBlock);
                break;
            case Workshop3DView.G_INFILL:
                title = "Relleno (todos los postes, de todos los grupos)";
                addInfillViews(v);
                beginInfillEdit();
                onClose = this::endInfillEdit;
                // Se resaltan todos los postes del relleno (los cambios son para todos).
                workshop3DView.setHighlight(new int[][]{{Workshop3DView.G_INFILL, -1}, {Workshop3DView.G_STROKE, -1}});
                break;
            case Workshop3DView.G_HUB:
                title = "Pieza del centro (modo Radial)";
                v.add(cbShowCenterHub);
                v.add(etHubDiameter);
                v.add(llHubBlock);
                break;
            case Workshop3DView.G_STROKE: {
                ProjectModel.CustomStroke st = aux < model.customStrokes.size() ? model.customStrokes.get(aux) : null;
                if (st == null) return;
                if (st.cubeFace == CubeBox.STROKE_SKIRT) {
                    title = "Solera de las patas";
                    v.add(llSkirtBlock);
                    break;
                }
                // Un poste de cualquier grupo: el material es de TODO el relleno (todos los grupos y la plantilla).
                // La cantidad de ese grupo se cambia con un toque y los botones - / +.
                title = "Relleno (todos los postes, de todos los grupos)";
                addInfillViews(v);
                beginInfillEdit();
                onClose = this::endInfillEdit;
                workshop3DView.setHighlight(new int[][]{{Workshop3DView.G_INFILL, -1}, {Workshop3DView.G_STROKE, -1}});
                break;
            }
            case Workshop3DView.G_ANCHOR:
            case Workshop3DView.G_PLATE:
                title = "Postes de anclaje y placas";
                v.add(llPostBlock);
                v.add(llPlateBlock);
                break;
            case Workshop3DView.G_HINGE:
                title = "Bisagras";
                addHingeViews(v);
                break;
            case Workshop3DView.G_LOCK:
                title = "Chapa / cerradura";
                v.add(llLockBlock);
                break;
            case Workshop3DView.G_POST:
            case Workshop3DView.G_LEG:
                // Postes de las esquinas o patas: el material (las patas son del mismo material que los postes), la
                // altura de las patas y la solera que rodea las patas.
                title = kind == Workshop3DView.G_POST ? "Postes de las esquinas y patas" : "Patas y su solera";
                v.add(llPostBlock);
                v.add(llLegBlock);
                v.add(llSkirtBlock);
                break;
            case Workshop3DView.G_GRILL:
                title = "Parrilla elevadiza";
                v.add(cbGrill);
                v.add(llGrillBlock);
                break;
            default:
                return;
        }
        List<View> ok = new ArrayList<>();
        for (View x : v) if (x != null) ok.add(x);
        openQuickViews(title, ok, onClose);
        // Si el menu no se pudo abrir, el grupo deja de estar en edicion.
        if (quickDialog == null && onClose != null) onClose.run();
    }

    // ------------------------------------------------------------------
    // Escaleras: puertas al inicio y / o arriba
    // ------------------------------------------------------------------

    /** Puertas de la escalera: distancia de las esquinas a las bisagras y altura de la chapa que se usan de verdad. */
    private double stairDoorHingeMargin() {
        List<StairDoor.Door> l = StairDoor.of(model);
        return !l.isEmpty() && l.get(0).hinge != null ? l.get(0).hingeMargin : model.hwHingeMarginCm;
    }

    private double stairDoorLockHeight() {
        List<StairDoor.Door> l = StairDoor.of(model);
        return !l.isEmpty() && l.get(0).lock != null ? l.get(0).lockV + StairDoor.GAP_CM : model.hwLockHeightCm;
    }

    /** Pone o quita la puerta de abajo (inicio) o de arriba de la escalera. */
    private void setStairDoor(int which, boolean on) {
        if (which == StairDoor.BOTTOM) model.stairDoorBottom = on;
        else model.stairDoorTop = on;
        if (on) {
            // De inicio: 2 bisagras tubulares de 1/2" a 5 cm de las esquinas (si no se habia elegido otra).
            if (spHingeType.getSelectedItemPosition() <= 0) {
                boolean prev = syncingInputs;
                syncingInputs = true;
                spHingeType.setSelection(5);
                syncingInputs = prev;
                model.hwHingeCount = 2;
                model.hwHingeMarginCm = 5.0;
            }
            // Bisagras del lado de un barandal que si exista (recta) o en el poste (helicoidal).
            if (model.shape.isStraightStair()) {
                int s = model.stairRailSide == 1 ? -1 : model.stairRailSide == 2 ? 1 : -1;
                if (which == StairDoor.BOTTOM) model.stairDoorHingeBottom = s;
                else model.stairDoorHingeTop = s;
            } else {
                if (which == StairDoor.BOTTOM) model.stairDoorHingeBottom = 1;
                else model.stairDoorHingeTop = 1;
            }
        }
        recalculateAll();
        if (on) {
            StairDoor.Door dr = StairDoor.find(model, which);
            Toast.makeText(this, dr == null
                            ? "No cabe la puerta: revisa que la escalera tenga pasamanos y su altura"
                            : StairDoor.name(which) + " agregada. Tócala dos veces para su marco, relleno, bisagras y chapa; "
                            + "arrastra las bisagras para cambiarlas de lado.",
                    Toast.LENGTH_LONG).show();
        }
    }

    /** Postes del relleno de las puertas de la escalera (los dos usan la misma cantidad). */
    private void changeStairDoorBars(int dir) {
        StairDoor.Door dr = StairDoor.find(model, pickSel == Workshop3DView.P_DOOR ? pickSelAux : StairDoor.BOTTOM);
        if (dr == null) {
            List<StairDoor.Door> all = StairDoor.of(model);
            dr = all.isEmpty() ? null : all.get(0);
        }
        int cur = dr != null ? dr.bars : Math.max(1, model.stairDoorBars);
        int next = cur + dir;
        if (next < 1) {
            Toast.makeText(this, "La puerta lleva al menos un poste de relleno", Toast.LENGTH_SHORT).show();
            return;
        }
        model.stairDoorBars = next;
        recalculateAll();
        StairDoor.Door now = StairDoor.find(model, dr != null ? dr.which : StairDoor.BOTTOM);
        if (now != null && dir > 0 && now.bars < next) {
            model.stairDoorBars = now.bars;
            recalculateAll();
            Toast.makeText(this, "Ya no caben más postes en la puerta", Toast.LENGTH_SHORT).show();
        }
    }

    /** Se soltaron las bisagras de una puerta de la escalera cerca de una orilla. */
    private void moveStairDoorHinge(int which, int side) {
        String msg;
        if (model.shape.isHelical()) {
            if (which == StairDoor.TOP && side < 0) {
                Toast.makeText(this, "En la puerta de arriba las bisagras solo van en el poste del final del pasamanos",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            msg = side < 0 ? "Bisagras en el tubo central" : "Bisagras en el poste del pasamanos";
        } else {
            StraightStair.Data sd = model.straightData;
            if (sd != null && !sd.railSides.contains(side)) {
                Toast.makeText(this, "De ese lado no hay pasamanos: las bisagras van en el poste del pasamanos",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            msg = "Bisagras en el poste " + StraightStair.sideName(side);
        }
        if (which == StairDoor.BOTTOM) model.stairDoorHingeBottom = side;
        else model.stairDoorHingeTop = side;
        recalculateAll();
        Toast.makeText(this, StairDoor.name(which) + ": " + msg + " (la chapa va del otro lado)", Toast.LENGTH_SHORT).show();
    }

    /** Dos toques sobre la puerta de la escalera: su marco, relleno, bisagras y chapa. */
    private void openStairDoorMenu(int kind, int which) {
        if (quickDialog != null) return;
        List<View> v = new ArrayList<>();
        String title;
        if (kind == Workshop3DView.P_DHINGE) {
            title = StairDoor.name(which) + ": bisagras";
            addHingeViews(v);
        } else if (kind == Workshop3DView.P_DLOCK) {
            title = StairDoor.name(which) + ": chapa / picaporte";
            v.add(llLockBlock);
        } else {
            title = StairDoor.name(which) + " (marco, relleno, bisagras y chapa)";
            v.add(llStairDoorOffer);
            v.add(llDoorMat);
            v.add(llStairDoorMat);
            addHingeViews(v);
            v.add(llLockBlock);
        }
        List<View> ok = new ArrayList<>();
        for (View x : v) if (x != null) ok.add(x);
        openQuickViews(title, ok, null);
    }

    /** Casillas y textos de las puertas de la escalera segun el modelo. */
    private void syncStairDoorViews() {
        boolean stairs = model.shape.isStepStair();
        boolean prev = syncingInputs;
        syncingInputs = true;
        if (cbStairDoorBottom.isChecked() != model.stairDoorBottom) cbStairDoorBottom.setChecked(model.stairDoorBottom);
        if (cbStairDoorTop.isChecked() != model.stairDoorTop) cbStairDoorTop.setChecked(model.stairDoorTop);
        syncingInputs = prev;
        boolean any = stairs && (model.stairDoorBottom || model.stairDoorTop);
        llStairDoorMat.setVisibility(any ? View.VISIBLE : View.GONE);
        if (llDoorMat != null && any) llDoorMat.setVisibility(View.VISIBLE);
        stairDoorInfPicker.refreshWide();
        List<StairDoor.Door> doors = StairDoor.of(model);
        StairDoor.Door d0 = doors.isEmpty() ? null : doors.get(0);
        tvStairDoorBars.setText(String.valueOf(d0 != null ? d0.bars : model.stairDoorBars));
        tvStairDoorInfo.setText(any && doors.isEmpty()
                ? "La puerta no cabe: revisa que haya pasamanos y la altura del pasamanos" : StairDoor.summary(doors));
        if (stairs && d0 != null) {
            // Bisagras y chapa de la puerta (en sus renglones del menu).
            if (d0.hinge != null) {
                tvHingeCount.setText(String.valueOf(d0.hingeCount));
                tvHingeMargin.setText(LocalizationHelper.formatShortLength(d0.hingeMargin, model.unitSystem));
            }
            if (d0.lock != null) {
                tvLockHeight.setText(LocalizationHelper.formatShortLength(d0.lockV + StairDoor.GAP_CM, model.unitSystem));
            }
            tvHardwareInfo.setText(StairDoor.summary(doors));
        }
    }

    /** Casillas del relleno: su seccion completa (y la pieza del centro en modo radial). */
    private void addInfillViews(List<View> v) {
        v.add(llInfillSection);
        if (model.infillType == ProjectModel.InfillType.PIZZA_RADIAL) {
            v.add(etHubDiameter);
            v.add(llHubBlock);
        }
    }

    /** Casillas de las bisagras: tipo (con su titulo), cantidad, distancia de las esquinas y precio. */
    private void addHingeViews(List<View> v) {
        v.add(vw(R.id.spHingeType));
        v.add(rowOf(R.id.btnHingeMinus));
        v.add(rowOf(R.id.btnHingeMarMinus));
        v.add(etHingePrice);
    }

    // ---- Relleno desde el menu rapido: el material que se elija es de TODOS los postes del relleno ----

    /** Material del relleno (y alterno) cuando se abrio el menu; null = no hay menu del relleno abierto. */
    private String quickInfillKey = null, quickAltKey = null;

    private static String specSig(ProjectModel.MatSpec sp) {
        return sp.key() + "|" + sp.edgeOn + "|" + sp.stockPrice;
    }

    private void beginInfillEdit() {
        quickInfillKey = specSig(model.infillSpec());
        quickAltKey = specSig(model.altSpec());
    }

    private void endInfillEdit() {
        quickInfillKey = null;
        quickAltKey = null;
        // Al cerrar, el resaltado regresa a la pieza que se habia tocado (sus botones - / + son de ella).
        if (framePickTurn()) workshop3DView.setHighlight(frameHighlight(pickSel, pickSelAux));
    }

    /**
     * Con el menu del relleno abierto, al cambiar el material (medida, calibre, cara ancha, precio) lo toman todos los
     * grupos del pincel, sin importar en que grupo se toco, ademas de la plantilla. Las soleras, los postes de
     * anclaje y las soleras de las patas del cubo llevan su propio material y no cambian.
     */
    private void applyInfillToAll() {
        if (quickInfillKey == null) return;
        String k = specSig(model.infillSpec());
        String ka = specSig(model.altSpec());
        boolean inf = !k.equals(quickInfillKey);
        boolean alt = !ka.equals(quickAltKey);
        if (!inf && !alt) return;
        for (ProjectModel.CustomStroke st : model.customStrokes) {
            if (st.solera || st.postMode == 3 || st.cubeFace == CubeBox.STROKE_SKIRT) continue;
            if (inf) st.spec = model.infillSpec();
            if (alt && st.altMaterial) st.altSpec = model.altSpec();
        }
        quickInfillKey = k;
        quickAltKey = ka;
    }

    // ---- Si la app se llega a cerrar por un error, se guarda que paso y se muestra al abrirla otra vez ----

    private static final String CRASH_PREFS = "proyectox_crash";

    private void installCrashLog() {
        final android.content.SharedPreferences sp = getSharedPreferences(CRASH_PREFS, MODE_PRIVATE);
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                String txt = sw.toString();
                if (txt.length() > 6000) txt = txt.substring(0, 6000);
                sp.edit().putString("last", txt).commit();
            } catch (Throwable ignored) {
            }
            if (prev != null) prev.uncaughtException(t, e);
        });
        final String last = sp.getString("last", "");
        if (last != null && !last.isEmpty()) {
            sp.edit().remove("last").apply();
            TextView tv = new TextView(this);
            tv.setText(last);
            tv.setTextIsSelectable(true);
            tv.setTextSize(11f);
            int pad = dp(12);
            tv.setPadding(pad, pad, pad, pad);
            ScrollView sc = new ScrollView(this);
            sc.addView(tv);
            new AlertDialog.Builder(this)
                    .setTitle("La app se cerró la vez pasada")
                    .setMessage("Copia este texto y mándalo para corregirlo:")
                    .setView(sc)
                    .setPositiveButton("Copiar", (d, w) -> {
                        android.content.ClipboardManager cm =
                                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("error", last));
                        Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Cerrar", null)
                    .show();
        }
    }

    /** Titulo del renglon de cantidad con la pieza elegida (null = el de siempre). */
    private String pickLabel() {
        switch (pickSel) {
            case Workshop3DView.P_RPOST: return "Postes del barandal por peldaño:";
            case Workshop3DView.P_BAR: return "Barandas (soleras) entre postes:";
            case Workshop3DView.P_ANCHOR:
            case Workshop3DView.P_PLATE:
                return "Postes de anclaje (lado " + StraightStair.sideName(pickSelAux - 2) + "):";
            case Workshop3DView.P_STRINGER:
            case Workshop3DView.P_TRI: return "Zancas (2 toques = menú):";
            case Workshop3DView.P_LANDING: return "Descanso (2 toques = menú):";
            case Workshop3DView.P_POLE: return "Poste central (2 toques = menú):";
            case Workshop3DView.P_LINK: return "Postes de unión (2 toques = menú):";
            case Workshop3DView.P_LPOST: return "Postes del descanso (2 toques = menú):";
            case Workshop3DView.P_DOOR:
                return StairDoor.name(pickSelAux) + ": postes del relleno (2 toques = menú):";
            case Workshop3DView.P_DHINGE:
                return StairDoor.name(pickSelAux) + ": bisagras (arrástralas para cambiar de lado):";
            case Workshop3DView.P_DLOCK:
                return StairDoor.name(pickSelAux) + ": chapa (2 toques = menú):";
            default: return null;
        }
    }

    private String pickCountText() {
        switch (pickSel) {
            case Workshop3DView.P_RPOST: {
                HelicalRail.Data rd = model.helRailData;
                int mid = model.shape.isHelical() && rd != null && rd.railOn ? rd.midPosts : model.helMidPosts;
                if (model.straightData != null && model.straightData.central()) mid = 0;
                return String.valueOf(1 + mid);
            }
            case Workshop3DView.P_BAR: {
                HelicalRail.Data rd = model.helRailData;
                return String.valueOf(model.shape.isHelical() && rd != null && rd.railOn ? rd.barRows : model.helRailBars);
            }
            case Workshop3DView.P_ANCHOR:
            case Workshop3DView.P_PLATE: {
                int side = pickSelAux - 2;
                int c = side > 0 && model.stairAnchorCountR > 0 ? model.stairAnchorCountR : model.stairAnchorCount;
                return String.valueOf(Math.max(1, c));
            }
            case Workshop3DView.P_DOOR: {
                StairDoor.Door dr = StairDoor.find(model, pickSelAux);
                return String.valueOf(dr != null ? dr.bars : model.stairDoorBars);
            }
            case Workshop3DView.P_DHINGE: {
                StairDoor.Door dr = StairDoor.find(model, pickSelAux);
                return String.valueOf(dr != null && dr.hinge != null ? dr.hingeCount : model.hwHingeCount);
            }
            default:
                return "";
        }
    }

    /** Postes de anclaje de un solo lado (el que se toco): cada lado puede llevar otra cantidad. */
    private void changeAnchorSide(int side, int dir) {
        if (!model.shape.isStraightStair() || side == 0) return;
        int maxA = model.straightData != null ? model.straightData.anchorMax : 2;
        int left = Math.max(1, model.stairAnchorCount);
        int right = Math.max(1, model.stairAnchorCountR > 0 ? model.stairAnchorCountR : model.stairAnchorCount);
        int cur = side < 0 ? left : right;
        int next = cur + dir;
        if (next < 1 || next > maxA) {
            Toast.makeText(this, next < 1 ? "Mínimo 1 poste de ese lado"
                    : "Ya no caben más postes de anclaje de ese lado", Toast.LENGTH_SHORT).show();
            return;
        }
        if (side < 0) {
            model.stairAnchorCountR = right;
            model.stairAnchorCount = next;
        } else {
            model.stairAnchorCountR = next;
        }
        // Los que se habian borrado de ese lado regresan (se reparten de nuevo).
        String skip = model.stairAnchorSkip == null ? "" : model.stairAnchorSkip;
        StringBuilder keep = new StringBuilder();
        for (String part : skip.split(";")) {
            if (part.isEmpty() || part.startsWith(side + ":")) continue;
            keep.append(part).append(';');
        }
        model.stairAnchorSkip = keep.toString();
        recalculateAll();
    }

    /**
     * Pincel sobre un peldaño: pone el relleno de los peldaños (con el material del relleno). A lo largo del fondo =
     * barrotes verticales, a lo largo del peldaño = horizontales; si ya habia del otro sentido, queda en cruz.
     */
    private void applyStepInfill(boolean alongDepth) {
        ProjectModel.InfillType want = alongDepth ? ProjectModel.InfillType.VERTICAL : ProjectModel.InfillType.HORIZONTAL;
        ProjectModel.InfillType cur = model.infillType;
        ProjectModel.InfillType next = want;
        if ((cur == ProjectModel.InfillType.VERTICAL && want == ProjectModel.InfillType.HORIZONTAL)
                || (cur == ProjectModel.InfillType.HORIZONTAL && want == ProjectModel.InfillType.VERTICAL)
                || cur == ProjectModel.InfillType.CROSS_HV) {
            next = ProjectModel.InfillType.CROSS_HV;
        }
        int idx = -1;
        for (int i = 0; i < infillOpts.length; i++) if (infillOpts[i] == next) idx = i;
        if (idx < 0) return;
        if (next == cur) {
            Toast.makeText(this, "Los peldaños ya tienen ese relleno: usa - / + para la cantidad", Toast.LENGTH_SHORT).show();
        } else {
            spInfillType.setSelection(idx);
            Toast.makeText(this, next == ProjectModel.InfillType.CROSS_HV ? "Relleno en cruz en los peldaños"
                    : alongDepth ? "Relleno a lo largo del fondo del peldaño" : "Relleno a lo largo del peldaño",
                    Toast.LENGTH_SHORT).show();
        }
    }

    // ---- Menu rapido (dos toques sobre una pieza): sus casillas, sin buscarlas en la pantalla ----

    /** Casillas que le tocan a cada pieza (las mismas de la pantalla; se pasan al menu y regresan al cerrarlo). */
    private int[] quickIds(int kind) {
        switch (kind) {
            case Workshop3DView.P_STEP:
            case Workshop3DView.P_INFILL:
                return new int[]{R.id.etHelRise, R.id.etHelTreadWide, R.id.etStairHeight, R.id.spStairAngleType,
                        R.id.spStairAngleSize, R.id.spStairAngleGauge, R.id.cbHelInverted, R.id.tvHelFrontLabel,
                        R.id.spHelFront, R.id.llInfillSection, R.id.llPaintFrame};
            case Workshop3DView.P_STRINGER:
            case Workshop3DView.P_TRI:
                return new int[]{R.id.llStraightBlock};
            case Workshop3DView.P_LANDING:
                return new int[]{R.id.llStraightBlock, R.id.llInfillSection};
            case Workshop3DView.P_RPOST:
            case Workshop3DView.P_HAND:
            case Workshop3DView.P_BAR:
                // Arriba de todo: se ofrece agregar la puerta al inicio y / o arriba.
                return new int[]{R.id.llStairDoorOffer, R.id.tvHelRailTitle, R.id.cbHelRail, R.id.llHelRailBlock};
            case Workshop3DView.P_ANCHOR:
            case Workshop3DView.P_VPOST:
            case Workshop3DView.P_HPOST:
            case Workshop3DView.P_PLATE:
            case Workshop3DView.P_LPOST:
                return new int[]{R.id.llPostBlock, R.id.llPlateBlock};
            case Workshop3DView.P_POLE:
                return new int[]{R.id.etHelDiam, R.id.etHelPoleLen, R.id.etHelPoleTop, R.id.etHelPolePrice,
                        R.id.llPaintPole, R.id.llPlateBlock};
            case Workshop3DView.P_LINK:
                return new int[]{R.id.tvHelLinkTitle, R.id.cbHelLink, R.id.llHelLinkMat};
            default:
                return new int[0];
        }
    }

    private static String quickTitle(int kind) {
        switch (kind) {
            case Workshop3DView.P_STEP:
            case Workshop3DView.P_INFILL: return "Peldaños";
            case Workshop3DView.P_STRINGER:
            case Workshop3DView.P_TRI: return "Zancas";
            case Workshop3DView.P_LANDING: return "Descanso";
            case Workshop3DView.P_RPOST:
            case Workshop3DView.P_HAND:
            case Workshop3DView.P_BAR: return "Pasamanos y barandal";
            case Workshop3DView.P_POLE: return "Poste central";
            case Workshop3DView.P_LINK: return "Postes de unión";
            case Workshop3DView.P_DOOR:
            case Workshop3DView.P_DHINGE:
            case Workshop3DView.P_DLOCK: return "Puerta de la escalera";
            default: return "Postes y placas";
        }
    }

    private android.app.Dialog quickDialog;
    /** Contenido del menu rapido mientras esta abierto (sus casillas siguen siendo las de la pantalla). */
    private android.view.ViewGroup quickBox;

    /**
     * Las casillas que estan en el menu rapido ya no estan en la pantalla: tambien se buscan ahi (si no, al recalcular
     * no se encontraban y la app se cerraba).
     */
    @Override
    public <T extends View> T findViewById(int id) {
        T v = super.findViewById(id);
        if (v == null && quickBox != null) v = quickBox.findViewById(id);
        return v;
    }

    /** Abre abajo un menu con las casillas de la pieza; la escalera queda arriba con la pieza resaltada. */
    private void openQuickMenu(int kind) {
        if (kind == Workshop3DView.P_DOOR || kind == Workshop3DView.P_DHINGE || kind == Workshop3DView.P_DLOCK) {
            openStairDoorMenu(kind, pickSelAux);
            return;
        }
        int[] ids = quickIds(kind);
        if (ids.length == 0 || quickDialog != null) return;
        List<View> views = new ArrayList<>();
        for (int id : ids) {
            View v = findViewById(id);
            if (v != null) views.add(v);
        }
        openQuickViews(quickTitle(kind), views, null);
    }

    /** Casilla "cara ancha al frente" que va junto a esa lista de calibre (null si no tiene). */
    private CheckBox wideBoxOf(View gauge) {
        MaterialPicker[] all = {framePicker, infillPicker, altPicker, anglePicker, stringerPicker, postPicker,
                skirtPicker, helLinkPicker, helPostPicker, helBarPicker, helHandPicker, hubPicker, doorPicker};
        for (MaterialPicker p : all) {
            if (p != null && p.spGauge == gauge) return p.cbWide;
        }
        return null;
    }

    /**
     * Abre abajo el menu rapido con esas casillas (las mismas de la pantalla; regresan a su lugar al cerrarlo).
     * Se mueve la casilla con su titulo (si es campo con titulo), el titulo suelto de arriba de una lista (texto sin
     * id) y la casilla de cara ancha que va con su calibre. onClose (opcional) corre al cerrar, antes de recalcular.
     */
    private void openQuickViews(String title, List<View> views, Runnable onClose) {
        if (views.isEmpty() || quickDialog != null) return;
        final List<View> moved = new ArrayList<>();
        for (View v0 : views) {
            View v = v0;
            for (View[] pr : labeledFields) if (pr[0] == v) v = pr[1];
            if (!(v.getParent() instanceof android.view.ViewGroup)) continue;
            android.view.ViewGroup par = (android.view.ViewGroup) v.getParent();
            int at = par.indexOfChild(v);
            if (v instanceof Spinner && at > 0) {
                View prev = par.getChildAt(at - 1);
                if (prev instanceof TextView && !(prev instanceof Button) && !(prev instanceof EditText)
                        && prev.getId() == View.NO_ID && !moved.contains(prev)) moved.add(prev);
            }
            if (!moved.contains(v)) moved.add(v);
            CheckBox wide = wideBoxOf(v0);
            if (wide != null && wide.getParent() != null && !moved.contains(wide)) moved.add(wide);
        }
        if (moved.isEmpty()) return;
        try {
            showQuickMenu(title, moved, onClose);
        } catch (RuntimeException ex) {
            // Si algo falla, todo regresa a su lugar y se avisa (sin cerrar la app).
            if (quickDialog != null) {
                try {
                    quickDialog.dismiss();
                } catch (RuntimeException ignored) {
                }
            }
            quickDialog = null;
            quickBox = null;
            Toast.makeText(this, "No se pudo abrir el menú rápido: " + ex, Toast.LENGTH_LONG).show();
        }
    }

    private void showQuickMenu(String titleText, final List<View> moved, final Runnable onClose) {
        final List<Object[]> home = new ArrayList<>(); // {padre, posicion, vista}
        for (View v : moved) {
            android.view.ViewGroup par = (android.view.ViewGroup) v.getParent();
            home.add(new Object[]{par, par.indexOfChild(v), v});
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(this);
        title.setText(titleText + " (cambia y se ve al momento)");
        title.setTextColor(android.graphics.Color.parseColor("#FACC15"));
        title.setTextSize(16f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        box.addView(title);
        for (View v : moved) {
            ((android.view.ViewGroup) v.getParent()).removeView(v);
            box.addView(v, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        Button done = new Button(this);
        done.setText("Listo");
        box.addView(done);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setBackgroundColor(android.graphics.Color.parseColor("#0F172A"));
        sv.addView(box);
        final android.app.Dialog dlg = new android.app.Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dlg.setContentView(sv);
        done.setOnClickListener(v -> dlg.dismiss());
        dlg.setOnDismissListener(di -> {
            // Todo regresa a su lugar en la pantalla (en el mismo orden).
            for (View v : moved) {
                android.view.ViewParent pp = v.getParent();
                if (pp instanceof android.view.ViewGroup) ((android.view.ViewGroup) pp).removeView(v);
            }
            java.util.Collections.sort(home, (x, y) -> Integer.compare((Integer) x[1], (Integer) y[1]));
            for (Object[] h : home) {
                android.view.ViewGroup par = (android.view.ViewGroup) h[0];
                int at = Math.min((Integer) h[1], par.getChildCount());
                par.addView((View) h[2], at);
            }
            quickDialog = null;
            quickBox = null;
            if (onClose != null) onClose.run();
            recalculateAll();
        });
        android.view.Window win = dlg.getWindow();
        if (win != null) {
            win.setGravity(android.view.Gravity.BOTTOM);
            win.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    (int) (getResources().getDisplayMetrics().heightPixels * 0.55));
            win.setDimAmount(0.15f);
        }
        quickDialog = dlg;
        quickBox = box;
        dlg.show();
        recalculateAll();
    }

    private boolean straightAngleTurn() {
        return model.shape.isStraightStair() && model.infillType == ProjectModel.InfillType.NONE;
    }

    /** Escalera recta: sube o baja la inclinacion de grado en grado (tambien cambia la casilla de inclinacion). */
    private void changeStraightAngle(double delta) {
        double next = Math.max(StraightStair.ANGLE_MIN, Math.min(StraightStair.ANGLE_MAX,
                Math.round(model.stairAngleDeg) + delta));
        if (Math.abs(next - model.stairAngleDeg) < 1e-9) {
            Toast.makeText(this, "La inclinación de la escalera va de 17° a 45°", Toast.LENGTH_SHORT).show();
            return;
        }
        model.stairAngleDeg = next;
        syncingInputs = true;
        etStairAngle.setText(String.format(Locale.US, "%.0f", next));
        syncingInputs = false;
        recalculateAll();
    }

    /** Cambia el nombre que se ve arriba de una casilla (el que se puso con labelField). */
    private void setFieldLabel(EditText et, String label) {
        for (View[] pr : labeledFields) {
            if (pr[0] != et || !(pr[1] instanceof LinearLayout)) continue;
            View first = ((LinearLayout) pr[1]).getChildAt(0);
            if (first instanceof TextView && !(first instanceof EditText)) ((TextView) first).setText(label);
        }
    }

    private void changeHelTilt(double delta) {
        model.helBarTiltDeg = Math.max(-75.0, Math.min(75.0, model.helBarTiltDeg + delta));
        recalculateAll();
    }

    /** Muestra u oculta lo que la plantilla activa no usa (en la escalera helicoidal solo queda lo que se ocupa). */
    private ProjectModel.ShapeType pickShape = null;

    private void applyShapeVisibility() {
        if (model.shape != pickShape) {
            // Otra plantilla: lo que se habia elegido en la vista ya no aplica.
            pickShape = model.shape;
            pickSel = 0;
            pickSelAux = 0;
            if (workshop3DView != null) workshop3DView.setHighlight(null);
        }
        boolean hel = model.shape.isStepStair();
        boolean helOnly = model.shape.isHelical();
        boolean straight = model.shape.isStraightStair();
        boolean cube = model.shape.isCube();
        int gone = hel ? View.GONE : View.VISIBLE;
        llBrushRow.setVisibility(gone);
        // Artefactos / aditamentos: solo en marco cuadrado / rectangular y de 3 lados.
        llHardwareBlock.setVisibility(Hardware.enabled(model) ? View.VISIBLE : View.GONE);
        llPostRow.setVisibility(gone);
        llShortRow.setVisibility(gone);
        etDepthCm.setVisibility(cube ? View.VISIBLE : View.GONE);
        // Cubo: del interior solo se usa el material (el diseño se dibuja con el pincel en la puerta y las paredes).
        int notCube = cube ? View.GONE : View.VISIBLE;
        spInfillType.setVisibility(notCube);
        tvSense1Label.setVisibility(notCube);
        findViewById(R.id.btnMinusBar).setVisibility(notCube);
        tvBarCount.setVisibility(notCube);
        findViewById(R.id.btnPlusBar).setVisibility(notCube);
        llSecondRow.setVisibility(notCube);
        // Cubo: grupos (cantidad) solo cuando ya hay algo dibujado; antes ese renglon es el tamaño de la puerta.
        int strokeBtns = (cube && model.customStrokes.isEmpty()) ? View.GONE : View.VISIBLE;
        btnStrokeMinus.setVisibility(strokeBtns);
        btnStrokePlus.setVisibility(strokeBtns);
        tvStrokeCount.setVisibility(strokeBtns);
        llSkirtBlock.setVisibility(cube && model.cubeLegCm > 0.0 ? View.VISIBLE : View.GONE);
        llSizeRow.setVisibility(gone);
        llMeasureRow.setVisibility(gone);
        spFrameMaterial.setVisibility(gone);
        spFrameProfile.setVisibility(gone);
        spFrameGauge.setVisibility(gone);
        framePicker.refreshWide();
        tvAltLabel.setVisibility(hel || cube ? View.GONE : View.VISIBLE);
        spAltTemplate.setVisibility(hel || cube ? View.GONE : View.VISIBLE);
        cbShowCenterHub.setVisibility(hel || cube ? View.GONE : View.VISIBLE);
        etHubDiameter.setVisibility(gone);
        if (hel) {
            etFrameGauge.setVisibility(View.GONE);
        } else {
            framePicker.updateFree();
        }
        llHelicalBlock.setVisibility(hel ? View.VISIBLE : View.GONE);
        // Escalera recta: sin poste central, sin cara curva, sin postes de union ni pasamanos en espiral.
        int onlyHel = helOnly ? View.VISIBLE : View.GONE;
        llStraightBlock.setVisibility(straight ? View.VISIBLE : View.GONE);
        etHelDiam.setVisibility(onlyHel);
        etHelPoleLen.setVisibility(View.GONE);
        etHelPoleTop.setVisibility(onlyHel);
        etHelPolePrice.setVisibility(onlyHel);
        findViewById(R.id.llPaintPole).setVisibility(onlyHel);
        findViewById(R.id.tvHelFrontLabel).setVisibility(onlyHel);
        spHelFront.setVisibility(onlyHel);
        findViewById(R.id.tvHelLinkTitle).setVisibility(onlyHel);
        cbHelLink.setVisibility(onlyHel);
        // Barandal y pasamanos: en la helicoidal y en la escalera recta (en la recta, sin espiral).
        int railVis = hel ? View.VISIBLE : View.GONE;
        findViewById(R.id.tvHelRailTitle).setVisibility(railVis);
        cbHelRail.setVisibility(railVis);
        cbHelRail.setText(straight ? "Incluir barandal y pasamanos (postes sobre la zanca, barandas inclinadas y pasamanos)"
                : "Incluir pasamanos (postes desde la esquina delantera del lado ancho de cada escalón)");
        findViewById(R.id.tvHelBarRule).setVisibility(onlyHel);
        setHandStyles(straight);
        if (!helOnly) llHelLinkMat.setVisibility(View.GONE);
        if (!hel) llHelRailBlock.setVisibility(View.GONE);
        ((TextView) findViewById(R.id.tvHelTitle)).setText(straight
                ? model.shape.label + ": medidas (en cm)" : "Escalera helicoidal: medidas (en cm)");
        int layout = model.shape.straightLayout();
        boolean central = straight && (layout == 1 || layout == 3);
        boolean onTop = straight && layout != 0;
        setFieldLabel(etStairWidth, !straight || layout == 0
                ? "Ancho de la escalera: de la cara de afuera de una zanca a la de la otra (cm)"
                : "Ancho de la escalera: largo de cada peldaño (cm)");
        etStairTopTail.setVisibility(straight && layout == 3 ? View.VISIBLE : View.GONE);
        etStairHPostLen.setVisibility(straight && hasStairStroke(StraightStair.STROKE_HPOST) ? View.VISIBLE : View.GONE);
        setAnchorSideOptions(central);
        ((TextView) findViewById(R.id.tvStairAnchorTitle)).setText(central
                ? "Postes de anclaje bajo la zanca central" : onTop ? "Postes de anclaje bajo las zancas"
                : "Postes de anclaje bajo las zancas (al ras de su cara interna)");
        ((View) findViewById(R.id.btnHelMidMinus).getParent()).setVisibility(onTop ? View.GONE : View.VISIBLE);
        if (straight) {
            cbHelRail.setText(onTop
                    ? "Incluir barandal y pasamanos (postes en la orilla de cada peldaño, barandas inclinadas y pasamanos)"
                    : "Incluir barandal y pasamanos (postes sobre la zanca, barandas inclinadas y pasamanos)");
        }
        setFieldLabel(etHelTreadWide, straight ? "Huella / ancho del escalón: fondo del peldaño (mínimo 20 cm)"
                : "Parte más ancha del peldaño (mínimo 35 cm)");
        setFieldLabel(etStairHeight, straight
                ? "Altura de la escalera: del piso a la cara del último escalón (cm)"
                : "Altura de la escalera: de la parte de abajo del tubo a la cara del último escalón (cm)");
        llPlateBlock.setVisibility((helOnly || model.shape.isStair() || (straight && straightHasFloorPosts()))
                ? View.VISIBLE : View.GONE);
        llPostBlock.setVisibility((model.shape.isStair() || cube || straight) ? View.VISIBLE : View.GONE);
        // Cubo: del bloque de postes solo queda el material (de los postes de las esquinas).
        // Escalera recta: lado de los postes de anclaje, cantidad por lado y su material (tambien el de los verticales).
        // Zanca central: sin postes de anclaje al piso (solo los horizontales del pincel, a los lados).
        llStairAnchorSide.setVisibility(straight && !central ? View.VISIBLE : View.GONE);
        boolean anchorsOn = straight && !central && model.stairAnchorSide > 0;
        llPostCountRow.setVisibility(cube || (straight && !anchorsOn) ? View.GONE : View.VISIBLE);
        tvPostInfo.setVisibility(cube || straight ? View.GONE : View.VISIBLE);
        cbPostOther.setVisibility(cube || straight ? View.GONE : View.VISIBLE);
        tvPostMatLabel.setVisibility(cube || straight ? View.VISIBLE : View.GONE);
        tvPostMatLabel.setText(straight ? "Material de los postes de anclaje y de los postes verticales (pincel)"
                : "Material de los postes de las esquinas (tubo, PTR cuadrado o rectangular)");
        ((TextView) findViewById(R.id.tvPostCountLabel)).setText(central ? "Postes de anclaje:"
                : straight ? "Postes de anclaje por lado:" : "Postes de anclaje (con los 2 de los extremos):");
        llPostMat.setVisibility((cube || straight || cbPostOther.isChecked()) ? View.VISIBLE : View.GONE);
        postPicker.refreshWide();
        if (cube != prevCube) {
            prevCube = cube;
            // Los trazos del cubo van en fraccion de cada cara: no sirven en otra plantilla (ni al reves).
            model.customStrokes.clear();
            model.activeStrokeIndex = -1;
            workshop3DView.setBrushMode(false, null);
            workshop3DView.setDeletePostMode(false, null);
            if (cube) {
                // Puerta del cubo: 2 bisagras por defecto (tubular de 1/2" si no habia), del lado izquierdo, a 5 cm.
                model.hwHingeCount = 2;
                model.hwHingeSide = 0;
                model.hwHingeMarginCm = 5.0;
                if (spHingeType.getSelectedItemPosition() <= 0) spHingeType.setSelection(5);
            }
        }
        if (helOnly != prevHelical) {
            prevHelical = helOnly;
            if (helOnly) {
                workshop3DView.setBrushMode(false, null);
                workshop3DView.setDeletePostMode(false, null);
            }
            // Escalera helicoidal: placa de 1/2" por defecto; barandales: 1/4" como siempre (se puede cambiar).
            spPlateThick.setSelection(helOnly ? 1 : 0);
        }
        if (straight != prevStraight) {
            prevStraight = straight;
            if (straight) {
                workshop3DView.setBrushMode(false, null);
                workshop3DView.setDeletePostMode(false, null);
                straightStartNone = true;
                // Huella de una escalera recta: 28 cm (si seguia la medida de la helicoidal).
                if ("35".equals(etHelTreadWide.getText().toString().trim())) {
                    syncingInputs = true;
                    etHelTreadWide.setText("28");
                    syncingInputs = false;
                }
            }
        }
    }

    /**
     * Barandal de proteccion y pasamanos: mientras no se dibujen postes, el boton de inclinacion es del marco
     * (solo el pasamanos tiene marco inclinable); en cuanto hay postes dibujados, es de los postes en turno.
     */
    private boolean stairFrameTiltTurn() {
        return model.shape == ProjectModel.ShapeType.STAIR_RAIL && model.customStrokes.isEmpty();
    }

    /** Pasamanos de escalera: sube o baja la inclinacion del marco (25° a 45°, de 5 en 5). El extremo de abajo-izquierda queda anclado al piso. */
    private void changeStairTilt(double delta) {
        double next = Math.max(25.0, Math.min(45.0, model.stairTiltDeg + delta));
        if (Math.abs(next - model.stairTiltDeg) < 1e-9) {
            Toast.makeText(this, "La inclinación del pasamanos va de 25° a 45°", Toast.LENGTH_SHORT).show();
            return;
        }
        model.stairTiltDeg = next;
        recalculateAll();
    }

    /** Aumenta (+1) o disminuye (-1) el tamano de los postes cortos del grupo activo. */
    private void changeShortLen(int dir) {
        if (grillTurn()) {
            // Parrilla vista desde arriba: este renglon es la altura de la parrilla = largo de los PTR que suben.
            changeGrillPost(dir);
            return;
        }
        if (legTurn()) {
            // Cubo: patas de 5 en 5 cm (0 = sin patas).
            double next = Math.max(0.0, Math.min(CubeBox.LEG_MAX_CM, model.cubeLegCm + dir * CubeBox.LEG_STEP_CM));
            model.cubeLegCm = next;
            recalculateAll();
            return;
        }
        if (templateTurn()) {
            // Plantilla intercalada: largo de los tramos cortos, de cm en cm (1/4" en pulgadas).
            double max = Math.max(2.0, Math.max(model.innerWidthCm, model.innerHeightCm) / 2.0 - 1.0);
            double next = Math.max(1.0, Math.min(max, model.altShortLenCm + dir * shortStepCm()));
            model.altShortLenCm = next;
            syncingInputs = true;
            etAltShortLen.setText(String.format(Locale.US, "%.1f",
                    LocalizationHelper.fromCmToInput(next, model.unitSystem)));
            syncingInputs = false;
            recalculateAll();
            return;
        }
        ProjectModel.CustomStroke s = activeStroke();
        if (s == null || s.postMode == 0 || s.postMode == 3) {
            Toast.makeText(this, "Dibuja o elige un grupo de postes cortos para cambiar su tamaño",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        double max = Math.max(10.0, Math.hypot(model.innerWidthCm, model.innerHeightCm));
        s.shortLenCm = Math.max(1.0, Math.min(max, shortLenOf(s) + dir * shortStepCm()));
        recalculateAll();
    }

    /**
     * Plantilla intercalada elegida y todavia sin grupos dibujados con el pincel: los botones de "Grupo" y de "Tamaño
     * poste corto" mueven la plantilla. En cuanto se dibuja con el pincel, regresan a los grupos en turno.
     */
    private boolean templateTurn() {
        return model.altTemplate != 0 && model.customStrokes.isEmpty()
                && !model.shape.isStepStair() && !model.shape.isCube();
    }

    /** Cubo: el grupo en turno es una solera de las patas (dibujada con el pincel en las patas). */
    private boolean skirtTurn() {
        if (!model.shape.isCube()) return false;
        ProjectModel.CustomStroke s = activeStroke();
        return s != null && s.cubeFace == CubeBox.STROKE_SKIRT;
    }

    /** Cubo: mientras no se dibuje nada en las caras (ni este en turno una solera de las patas): tamaño de la puerta. */
    private boolean doorTurnNow() {
        if (!model.shape.isCube() || skirtTurn()) return false;
        for (ProjectModel.CustomStroke st : model.customStrokes) {
            if (st.cubeFace != CubeBox.STROKE_SKIRT) return false;
        }
        return true;
    }

    /** Cubo: el renglon de "Tamaño poste corto" mueve las patas, salvo que el grupo en turno sea de postes cortos. */
    private boolean legTurn() {
        if (!model.shape.isCube()) return false;
        ProjectModel.CustomStroke s = activeStroke();
        return s == null || (s.postMode != 1 && s.postMode != 2);
    }

    /** Cubo: agranda (+1) o achica (-1) la puerta de 5 en 5 % del hueco del frente. */
    private void changeDoorSize(int dir) {
        int next = Math.max(CubeBox.PCT_MIN, Math.min(CubeBox.PCT_MAX, model.cubeDoorPct + dir * CubeBox.PCT_STEP));
        if (next == model.cubeDoorPct) {
            Toast.makeText(this, dir > 0 ? "La puerta ya llena el frente del cubo"
                    : "La puerta ya está en su tamaño mínimo", Toast.LENGTH_SHORT).show();
            return;
        }
        model.cubeDoorPct = next;
        recalculateAll();
    }

    /** Cuanto suben / bajan los barrotes con +/-: plantilla 1 de 2 en 2, plantilla 2 de 3 en 3. */
    private int templateStep() {
        if (model.altTemplate == 1) return 2;
        if (model.altTemplate == 2) return 3;
        return 1;
    }

    /** Si hay que usar el material alterno (pincel intercalado o grupos ya dibujados con el). */
    private boolean altInUse() {
        if (model.brushAltOn) return true;
        for (ProjectModel.CustomStroke st : model.customStrokes) {
            if (st.altMaterial) return true;
        }
        return false;
    }

    private void recalculateAll() {
        int sIdx = spShape.getSelectedItemPosition();
        if (sIdx == 0) model.shape = ProjectModel.ShapeType.RECTANGLE;
        else if (sIdx == 1) model.shape = ProjectModel.ShapeType.HEXAGON;
        else if (sIdx == 2) model.shape = ProjectModel.ShapeType.OCTAGON;
        else if (sIdx == 3) model.shape = ProjectModel.ShapeType.DOOR3;
        else if (sIdx == 4) model.shape = ProjectModel.ShapeType.CIRCLE;
        else if (sIdx == 5) model.shape = ProjectModel.ShapeType.ARCH;
        else if (sIdx == 6) model.shape = ProjectModel.ShapeType.ROUNDED;
        else if (sIdx == 7) model.shape = ProjectModel.ShapeType.STAIR_GUARD;
        else if (sIdx == 8) model.shape = ProjectModel.ShapeType.STAIR_RAIL;
        else if (sIdx == 9) model.shape = ProjectModel.ShapeType.STAIR_HELICAL;
        else if (sIdx == 10) model.shape = ProjectModel.ShapeType.STAIR_STRAIGHT;
        else if (sIdx == 11) model.shape = ProjectModel.ShapeType.STAIR_CENTRAL_TRI;
        else if (sIdx == 12) model.shape = ProjectModel.ShapeType.STAIR_TOP_TRI;
        else if (sIdx == 13) model.shape = ProjectModel.ShapeType.STAIR_BENT;
        else model.shape = ProjectModel.ShapeType.CUBE;
        // El poste de anclaje solo existe en las plantillas de barandal de escalera.
        if (model.brushPostMode == 3 && !model.shape.isStair()) model.brushPostMode = 0;
        etCornerRadius.setVisibility(model.shape == ProjectModel.ShapeType.ROUNDED ? View.VISIBLE : View.GONE);
        applyShapeVisibility();

        // En la escalera helicoidal la lista del interior solo trae vertical, horizontal y cruz (vistas desde arriba).
        setInfillOptions(model.shape.isStraightStair() ? INFILL_STRAIGHT
                : (model.shape.isHelical() ? INFILL_HEL : INFILL_ALL));
        if (straightStartNone) {
            straightStartNone = false;
            if (spInfillType.getSelectedItemPosition() != 0) {
                silentInfillPos = 0;
                spInfillType.setSelection(0);
            }
        }
        model.infillType = infillAt(spInfillType.getSelectedItemPosition());
        // Al elegir el relleno de los peldaños, los botones de cantidad vuelven a ser de los barrotes.
        if (lastStairInfill != null && lastStairInfill != model.infillType) stairRailPicked = false;
        lastStairInfill = model.infillType;

        MaterialPicker fpk = model.shape.isStepStair() ? anglePicker : framePicker;
        MaterialCatalog.Size fp = fpk.size();
        model.frameProfileName = fp.profileName;
        model.frameSideAIn = fp.sideAIn;
        model.frameSideBIn = fp.sideBIn;
        model.frameMaterialDesc = fp.pdfDesc;
        model.frameRound = fp.round;
        model.frameGauge = fpk.gaugeText();

        MaterialCatalog.Size ip = infillPicker.size();
        model.infillProfileName = ip.profileName;
        model.infillSideAIn = ip.sideAIn;
        model.infillSideBIn = ip.sideBIn;
        model.infillMaterialDesc = ip.pdfDesc;
        model.infillRound = ip.round;
        model.infillSolera = ip.solera;
        model.infillGauge = infillPicker.gaugeText();
        model.infillEdgeOn = !infillPicker.wide();

        // Material alterno: mientras la persona no lo elija a mano, es el tipo contrario al de relleno.
        if (!altCustom) {
            int[] want = MaterialCatalog.complementOf(infillPicker.size());
            if (altPicker.typeIdx != want[0] || altPicker.sizeIdx != want[1]) {
                altPicker.set(want[0], want[1], 0);
            }
        }
        MaterialCatalog.Size ap = altPicker.size();
        model.altProfileName = ap.profileName;
        model.altSideAIn = ap.sideAIn;
        model.altSideBIn = ap.sideBIn;
        model.altMaterialDesc = ap.pdfDesc;
        model.altRound = ap.round;
        model.altSolera = ap.solera;
        model.altGauge = altPicker.gaugeText();
        model.altEdgeOn = !altPicker.wide();
        model.altStockPrice = Math.max(0.0, parseDouble(etAltPrice, 240.0));
        model.altTemplate = (model.shape.isStepStair() || model.shape.isCube()) ? 0 : spAltTemplate.getSelectedItemPosition();
        model.altShortLenCm = Math.max(1.0, LocalizationHelper.toCmFromInput(parseDouble(etAltShortLen, 15.0), model.unitSystem));
        etAltShortLen.setVisibility(model.shape.isStepStair() || model.shape.isCube() || model.altTemplate == 0
                ? View.GONE : View.VISIBLE);
        llAltBlock.setVisibility((altInUse() && !model.shape.isStepStair()) ? View.VISIBLE : View.GONE);

        double rawW = parseDouble(etWidthCm, 100.0);
        double rawH = parseDouble(etHeightCm, 100.0);
        model.widthCm = LocalizationHelper.toCmFromInput(rawW, model.unitSystem);
        model.heightCm = LocalizationHelper.toCmFromInput(rawH, model.unitSystem);
        model.cubeDepthCm = Math.max(1.0, LocalizationHelper.toCmFromInput(parseDouble(etDepthCm, 50.0), model.unitSystem));
        model.cornerRadiusCm = Math.max(0.0, LocalizationHelper.toCmFromInput(parseDouble(etCornerRadius, 10.0), model.unitSystem));

        model.isOuterMeasure = cbOuterMeasure.isChecked();
        model.frameMitreCut = cbMitreCut.isChecked();
        model.frameEdgeOn = !framePicker.wide();
        model.enableSecondDirection = cbSecondDirection.isChecked();
        model.showCenterHubCircle = cbShowCenterHub.isChecked();

        double rawStockLen = Math.max(0.5, parseDouble(etFrameStockLen, 6.0));
        model.frameStockLenM = (model.unitSystem == ProjectModel.UnitSystem.IMPERIAL)
                ? (rawStockLen * 30.48) / 100.0 : rawStockLen;

        model.frameStockPrice = Math.max(0.0, parseDouble(etFrameStockPrice, 380.0));
        model.infillStockLenM = model.frameStockLenM;
        model.infillStockPrice = Math.max(0.0, parseDouble(etInfillPrice, 240.0));
        applyInfillToAll();

        model.centerHubDiameterCm = Math.max(0.0, LocalizationHelper.toCmFromInput(parseDouble(etHubDiameter, 0.0), model.unitSystem));
        readHubPiece();
        readDoors();
        model.kerfMm = Math.max(0.0, parseDouble(etKerfMm, 2.5));
        model.minUsableScrapCm = Math.max(0.0, LocalizationHelper.toCmFromInput(parseDouble(etMinScrapCm, 25.0), model.unitSystem));
        model.laborCost = Math.max(0.0, parseDouble(etLaborCost, 0.0));
        model.consumablesCost = Math.max(0.0, parseDouble(etConsumables, 0.0));
        model.paintCost = Math.max(0.0, parseDouble(etPaintCost, 0.0));
        model.plateThickCm = spPlateThick.getSelectedItemPosition() == 1 ? 1.27 : ProjectModel.PLATE_THICK_CM;
        // Cubo: los postes de las esquinas siempre llevan su propio material (puede ser el mismo que el del marco).
        model.postOther = (cbPostOther.isChecked() && model.shape.isStair()) || model.shape.isCube();
        MaterialCatalog.Size pz = postPicker.size();
        model.postProfileName = pz.profileName;
        model.postSideAIn = pz.sideAIn;
        model.postSideBIn = pz.sideBIn;
        model.postMaterialDesc = pz.pdfDesc;
        model.postRound = pz.round;
        model.postGauge = postPicker.gaugeText();
        model.postEdgeOn = !postPicker.wide();
        model.postStockPrice = Math.max(0.0, parseDouble(etPostPrice, 380.0));
        MaterialCatalog.Size kz = skirtPicker.size();
        model.cubeSkirtProfileName = kz.profileName;
        model.cubeSkirtGauge = skirtPicker.gaugeText();
        model.cubeSkirtThickIn = kz.sideAIn;
        model.cubeSkirtWidthIn = kz.sideBIn;
        model.cubeSkirtPrice = Math.max(0.0, parseDouble(etSkirtPrice, 0.0));
        // Escalera helicoidal: estas medidas se capturan siempre en cm.
        model.helRiseCm = parseDouble(etHelRise, 19.0);
        model.helTreadWideCm = parseDouble(etHelTreadWide, 35.0);
        model.helDiamCm = parseDouble(etHelDiam, 160.0);
        // Altura de la escalera (helicoidal y recta): del piso a la cara del ultimo escalon. El largo del tubo de la
        // helicoidal sale de la altura y de lo que sobresale arriba del ultimo escalon.
        model.stairHeightCm = Math.max(16.0, parseDouble(etStairHeight, 300.0));
        model.helPoleInCm = model.stairHeightCm;
        model.stairAngleDeg = Math.max(StraightStair.ANGLE_MIN, Math.min(StraightStair.ANGLE_MAX,
                parseDouble(etStairAngle, 35.0)));
        model.stairWidthCm = Math.max(StraightStair.WIDTH_MIN, parseDouble(etStairWidth, 90.0));
        MaterialCatalog.Size zz = stringerPicker.size();
        model.stringerProfileName = zz.profileName;
        model.stringerDesc = zz.pdfDesc;
        model.stringerSideAIn = Math.max(zz.sideAIn, zz.sideBIn);
        model.stringerSideBIn = Math.min(zz.sideAIn, zz.sideBIn);
        model.stringerChannel = zz.channel;
        model.stringerThickMm = stringerPicker.gauge().mm;
        model.stringerGauge = stringerPicker.gaugeText();
        model.stringerWebOut = spStringerWeb.getSelectedItemPosition() == 0;
        spStringerWeb.setVisibility(zz.channel ? View.VISIBLE : View.GONE);
        model.stringerPrice = Math.max(0.0, parseDouble(etStringerPrice, 0.0));
        int anchorPos = Math.max(0, spStairAnchorSide.getSelectedItemPosition());
        // Zanca central: "bajo la zanca central" (los postes van al centro, uno por posicion).
        model.stairAnchorSide = anchorCentral ? (anchorPos > 0 ? 3 : 0) : anchorPos;
        model.stairHPostLenCm = Math.max(5.0, parseDouble(etStairHPostLen, 20.0));
        model.stairTopTailCm = Math.max(5.0, parseDouble(etStairTopTail, 20.0));
        if (model.stairRailSide < 1 || model.stairRailSide > 3) model.stairRailSide = 2;
        model.stairFlights = Math.max(0, spStairFlights.getSelectedItemPosition());
        model.helPoleTopCm = Math.max(0.0, parseDouble(etHelPoleTop, 0.0));
        model.helPolePrice = Math.max(0.0, parseDouble(etHelPolePrice, 0.0));
        model.helAngleInverted = cbHelInverted.isChecked();
        model.helFrontCurved = spHelFront.getSelectedItemPosition() == 1;
        // Postes de union y pasamanos (solo escalera helicoidal).
        model.helLinkOn = cbHelLink.isChecked();
        llHelLinkMat.setVisibility(model.helLinkOn && model.shape.isHelical() ? View.VISIBLE : View.GONE);
        MaterialCatalog.Size lz = helLinkPicker.size();
        model.helLinkProfileName = lz.profileName;
        model.helLinkDesc = lz.pdfDesc;
        model.helLinkSideAIn = lz.sideAIn;
        model.helLinkSideBIn = lz.sideBIn;
        model.helLinkRound = lz.round;
        model.helLinkSolera = lz.solera;
        model.helLinkAngle = lz.angle;
        model.helLinkGauge = helLinkPicker.gaugeText();
        model.helLinkWide = helLinkPicker.wide();
        model.helLinkPrice = Math.max(0.0, parseDouble(etHelLinkPrice, 0.0));
        model.helRailOn = cbHelRail.isChecked();
        llHelRailBlock.setVisibility(model.helRailOn && model.shape.isStepStair() ? View.VISIBLE : View.GONE);
        model.helRailHeightCm = Math.max(30.0, Math.min(150.0, parseDouble(etHelRailHeight, 90.0)));
        MaterialCatalog.Size hz = helPostPicker.size();
        model.helPostProfileName = hz.profileName;
        model.helPostDesc = hz.pdfDesc;
        model.helPostSideAIn = hz.sideAIn;
        model.helPostSideBIn = hz.sideBIn;
        model.helPostRound = hz.round;
        model.helPostSolera = hz.solera;
        model.helPostAngle = hz.angle;
        model.helPostGauge = helPostPicker.gaugeText();
        model.helPostWide = helPostPicker.wide();
        model.helPostPrice = Math.max(0.0, parseDouble(etHelPostPrice, 0.0));
        MaterialCatalog.Size bz = helBarPicker.size();
        model.helBarProfileName = bz.profileName;
        model.helBarDesc = bz.pdfDesc;
        model.helBarSideAIn = bz.sideAIn;
        model.helBarSideBIn = bz.sideBIn;
        model.helBarRound = bz.round;
        model.helBarSolera = bz.solera;
        model.helBarAngle = bz.angle;
        model.helBarGauge = helBarPicker.gaugeText();
        model.helBarWide = helBarPicker.wide();
        model.helBarPrice = Math.max(0.0, parseDouble(etHelBarPrice, 0.0));
        MaterialCatalog.Size az = helHandPicker.size();
        model.helHandProfileName = az.profileName;
        model.helHandDesc = az.pdfDesc;
        model.helHandSideAIn = az.sideAIn;
        model.helHandSideBIn = az.sideBIn;
        model.helHandRound = az.round;
        model.helHandSolera = az.solera;
        model.helHandAngle = az.angle;
        model.helHandGauge = helHandPicker.gaugeText();
        model.helHandWide = helHandPicker.wide();
        model.helHandPrice = Math.max(0.0, parseDouble(etHelHandPrice, 0.0));
        // Escaleras: postes del relleno de sus puertas.
        MaterialCatalog.Size sdz = stairDoorInfPicker.size();
        model.stairDoorInfProfileName = sdz.profileName;
        model.stairDoorInfDesc = sdz.pdfDesc;
        model.stairDoorInfSideAIn = sdz.sideAIn;
        model.stairDoorInfSideBIn = sdz.sideBIn;
        model.stairDoorInfRound = sdz.round;
        model.stairDoorInfSolera = sdz.solera;
        model.stairDoorInfGauge = stairDoorInfPicker.gaugeText();
        model.stairDoorInfEdgeOn = !stairDoorInfPicker.wide();
        model.stairDoorInfPrice = Math.max(0.0, parseDouble(etStairDoorInfPrice, 0.0));
        model.helHandStyle = Math.max(0, spHelHandStyle.getSelectedItemPosition());
        // Esquina rolada: postes y pasamanos son una sola pieza del material del pasamanos.
        boolean oneMat = model.helHandStyle == 1;
        llHelPostMat.setVisibility(oneMat ? View.GONE : View.VISIBLE);
        // Sin pasamanos: se esconde el material del pasamanos (no lleva).
        int handMat = model.helHandStyle == 3 ? View.GONE : View.VISIBLE;
        tvHelHandMatLabel.setVisibility(handMat);
        findViewById(R.id.spHelHandType).setVisibility(handMat);
        findViewById(R.id.spHelHandSize).setVisibility(handMat);
        findViewById(R.id.spHelHandGauge).setVisibility(handMat);
        if (helHandPicker.cbWide != null) {
            if (handMat == View.GONE) helHandPicker.cbWide.setVisibility(View.GONE);
            else helHandPicker.refreshWide();
        }
        View hpWrap = (View) etHelHandPrice.getParent();
        if (hpWrap != null && hpWrap.getId() == View.NO_ID) hpWrap.setVisibility(handMat);
        tvHelHandMatLabel.setText(oneMat
                ? "Material del pasamanos y de los postes (una sola pieza con la esquina rolada)"
                : "Material del pasamanos");
        readPaintRows();
        model.hwHingeType = Math.max(0, spHingeType.getSelectedItemPosition());
        model.hwLockType = Math.max(0, spLockType.getSelectedItemPosition());
        model.hwHingePrice = Math.max(0.0, parseDouble(etHingePrice, 0.0));
        model.hwLockPrice = Math.max(0.0, parseDouble(etLockPrice, 0.0));
        // Parrilla elevadiza: solo en el cubo (apagada por defecto).
        model.cubeGrillOn = model.shape.isCube() && cbGrill.isChecked();
        cbGrill.setVisibility(model.shape.isCube() ? View.VISIBLE : View.GONE);
        llGrillBlock.setVisibility(model.cubeGrillOn ? View.VISIBLE : View.GONE);
        // Bisagras / chapa: sus renglones solo se ven cuando se eligio una.
        int hingeRows = model.hwHingeType > 0 ? View.VISIBLE : View.GONE;
        ((View) findViewById(R.id.btnHingeMinus).getParent()).setVisibility(hingeRows);
        ((View) findViewById(R.id.btnHingeMarMinus).getParent()).setVisibility(hingeRows);
        etHingePrice.setVisibility(hingeRows);
        int lockRows = model.hwLockType > 0 ? View.VISIBLE : View.GONE;
        ((View) findViewById(R.id.btnLockMinus).getParent()).setVisibility(lockRows);
        etLockPrice.setVisibility(lockRows);

        GeometryEngine.calculate(model);
        if (model.countsClamped) {
            // Ya no cabian mas barrotes con 1 cm de luz libre: el motor dejo la cantidad maxima que si cabe.
            tvBarCount.setText(String.valueOf(model.infillCount));
            tvSecondCount.setText(String.valueOf(model.secondCount));
            Toast.makeText(this, "Se ajustó la cantidad: ya no caben más barrotes (luz libre mínima 1 cm)",
                    Toast.LENGTH_SHORT).show();
        }
        syncStrokeControls();
        if (model.shape.isStraightStair()) {
            int maxA = model.straightData != null ? model.straightData.anchorMax : 2;
            int cl = Math.max(1, Math.min(maxA, model.stairAnchorCount));
            int cr = Math.max(1, Math.min(maxA, model.stairAnchorCountR > 0 ? model.stairAnchorCountR : model.stairAnchorCount));
            tvPostCount.setText(cl == cr ? String.valueOf(cl) : cl + " / " + cr);
        }
        if (model.shape.isStair()) {
            tvPostCount.setText(String.valueOf(model.anchorPostsN));
            tvPostInfo.setText(String.format(Locale.US,
                    "Separación entre postes: %s (estándar 1.20 a 1.50 m; máximo 2.00 m). Se pueden usar de %d a %d postes.",
                    LocalizationHelper.formatShortLength(model.anchorSpacingCm, model.unitSystem),
                    model.anchorPostsMin, model.anchorPostsMax));
        }
        Hardware.Data hwd = model.hwData;
        tvHingeCount.setText(String.valueOf(hwd != null && hwd.hinge != null ? hwd.hingeCount : model.hwHingeCount));
        tvHingeMargin.setText(LocalizationHelper.formatShortLength(
                hwd != null && hwd.hinge != null ? hwd.hingeMargin : model.hwHingeMarginCm, model.unitSystem));
        tvLockHeight.setText(LocalizationHelper.formatShortLength(
                hwd != null && hwd.lock != null ? hwd.lockY - hwd.floorY : model.hwLockHeightCm, model.unitSystem));
        tvHardwareInfo.setText(hwd == null ? "" : hwd.info);
        syncStairDoorViews();
        if (model.shape.isCube() && model.cubeGrillOn) {
            CubeBox.Grill g = model.cubeData != null ? model.cubeData.grill : null;
            tvGrillHeight.setText(LocalizationHelper.formatShortLength(g != null ? g.height : model.cubeGrillHeightCm,
                    model.unitSystem));
            tvGrillBars.setText(String.valueOf(g != null ? g.bars : model.cubeGrillBars));
            tvGrillPost.setText(LocalizationHelper.formatShortLength(grillPostLen(), model.unitSystem));
            tvGrillInfo.setText(g == null ? "El cubo es muy chico para la parrilla (mínimo 10 cm por dentro)."
                    : String.format(Locale.US, "Parrilla %s x %s (por dentro de la cara interna del marco) | luz entre varillas %s | sube hasta %s",
                    LocalizationHelper.formatShortLength(g.gw, model.unitSystem),
                    LocalizationHelper.formatShortLength(g.gd, model.unitSystem),
                    LocalizationHelper.formatShortLength(g.barGap, model.unitSystem),
                    LocalizationHelper.formatShortLength(g.maxHeight, model.unitSystem)));
        }
        if (model.shape.isCube()) {
            llSkirtBlock.setVisibility(model.cubeLegCm > 0.0 ? View.VISIBLE : View.GONE);
        }
        llLegBlock.setVisibility(model.shape.isCube() ? View.VISIBLE : View.GONE);
        // Altura de las patas escrita: se pone al dia si cambio con los botones (sin pisar lo que se esta escribiendo).
        double legIn = LocalizationHelper.toCmFromInput(parseDouble(etCubeLeg, 0.0), model.unitSystem);
        if (Math.abs(Math.min(CubeBox.LEG_MAX_CM, Math.max(0.0, legIn)) - model.cubeLegCm) > 0.01) {
            boolean prevSync = syncingInputs;
            syncingInputs = true;
            double shown = LocalizationHelper.fromCmToInput(model.cubeLegCm, model.unitSystem);
            etCubeLeg.setText(String.format(Locale.US, "%.1f", shown).replaceAll("\\.0$", ""));
            syncingInputs = prevSync;
        }
        if (DoorLeaves.on(model)) {
            double[] lr = DoorLeaves.leafRect(model, 0);
            int dn = DoorLeaves.count(model);
            tvDoorInfo.setText(String.format(Locale.US, "%s %s x %s%s | 1/8\" de luz con el marco%s | Toca la puerta en la vista "
                            + "(2 toques) para sus bisagras, chapa y relleno",
                    dn == 2 ? "2 hojas de" : "Puerta de",
                    LocalizationHelper.formatShortLength(lr[2], model.unitSystem),
                    LocalizationHelper.formatShortLength(lr[3], model.unitSystem),
                    dn == 2 ? " cada una" : "", dn == 2 ? " y entre las hojas" : ""));
        } else {
            tvDoorInfo.setText("");
        }
        ProjectModel.HubPiece hp = model.hubPiece;
        tvHubInfo.setText(hp == null ? (model.hubPieceType > 0 ? "Pon barrotes en modo Radial para usar la pieza del centro." : "")
                : String.format(Locale.US, "%s Ø ext. %s | Los postes llegan a %s del centro%s",
                hp.type == 1 ? "Tubo del centro" : "Aro de PTR rolado",
                LocalizationHelper.formatShortLength(2.0 * hp.rOut, model.unitSystem),
                LocalizationHelper.formatShortLength(GeometryEngine.hubRadius(model, model.infillFaceCm), model.unitSystem),
                GeometryEngine.hubRadius(model, model.infillFaceCm) > hp.rOut + 0.05
                        ? " (el núcleo es más grande que la pieza)" : " (a tope contra la pieza)"));
        if (model.shape.isStraightStair()) {
            StraightStair.Data sd = model.straightData;
            tvHelSteps.setText(sd == null ? "" : String.format(Locale.US,
                    "Peldaños calculados: %d | cada uno sube %.1f cm y avanza %.1f cm | inclinación %.0f° | "
                            + "largo en planta %.1f cm | zancas de %.1f cm%s",
                    sd.n, sd.rise, sd.going, sd.angleDeg, sd.run, sd.stringerLen,
                    sd.needH > 0.0 ? String.format(Locale.US,
                            " | AVISO: la zanca no cubre todo el peldaño (ocupa %.1f cm de peralte)", sd.needH) : ""));
        }
        if (model.shape.isHelical()) {
            tvHelSteps.setText(String.format(Locale.US,
                    "Peldaños calculados: %d | cada uno gira %.1f° | sube %.1f cm | ancho mayor %.1f cm | Ø %.0f cm",
                    model.helSteps, model.helTurnDeg > 0.0 ? model.helTurnDeg : model.helStepAngleDeg,
                    model.helRiseCm, model.helTreadWideCm, model.helDiamCm));
            HelicalRail.Data rd = model.helRailData;
            tvHelBars.setText(String.valueOf(rd != null && rd.railOn ? rd.barRows : model.helRailBars));
            tvHelRailInfo.setText(rd == null ? "" : rd.info);
            tvHelMid.setText(String.valueOf(rd != null && rd.railOn ? rd.midPosts : model.helMidPosts));
        }
        workshop3DView.setModel(model);

        tvLiveBanner.setText(model.cornerAngleSummary + "\n" + model.spacingAdvisory);

        StringBuilder sb = new StringBuilder();
        sb.append("=== LISTA DE CORTES ===\n");
        for (ProjectModel.CutPiece cp : model.cutList) {
            sb.append(String.format(Locale.US, "• Nº %s | %dx %s | %s\n  %s\n",
                    (cp.label == null || cp.label.isEmpty()) ? "-" : cp.label,
                    cp.quantity, cp.profileName,
                    cp.lengthCm > 0.0 ? LocalizationHelper.formatLength(cp.lengthCm, model.unitSystem) : "sin medida",
                    cp.cutAngles));
        }

        sb.append("\n=== OPTIMIZACIÓN DE TRAMOS (")
                .append(LocalizationHelper.formatStockLength(model.frameStockLenM, model.unitSystem))
                .append(") ===\n");
        appendStockText(sb, model.frameStockResult);
        if (model.infillStockResult != null) {
            sb.append("\n");
            appendStockText(sb, model.infillStockResult);
        }
        if (model.altStockResult != null) {
            sb.append("\n");
            appendStockText(sb, model.altStockResult);
        }
        for (ProjectModel.StockResult xr : model.extraStockResults) {
            sb.append("\n");
            appendStockText(sb, xr);
        }

        sb.append("\n=== RESUMEN DE COSTOS ===\n");
        sb.append("• Tramos de material: ").append(LocalizationHelper.formatMoney(model.totalPurchaseCost, model)).append("\n");
        sb.append("• Mano de obra:     ").append(LocalizationHelper.formatMoney(model.laborCost, model)).append("\n");
        sb.append("• Consumibles:      ").append(LocalizationHelper.formatMoney(model.consumablesCost, model)).append("\n");
        sb.append("• Pintura:          ").append(LocalizationHelper.formatMoney(model.paintCost, model)).append("\n");
        if (model.hardwareCost > 0.0) {
            sb.append("• Aditamentos:      ").append(LocalizationHelper.formatMoney(model.hardwareCost, model)).append("\n");
        }
        if (model.paintColorsCost > 0.0 || !model.paintSummary.isEmpty()) {
            sb.append("• Pintura por color: ").append(LocalizationHelper.formatMoney(model.paintColorsCost, model)).append("\n");
            sb.append("  ").append(model.paintSummary).append("\n");
        }
        sb.append("• TOTAL GENERAL:    ").append(LocalizationHelper.formatMoney(model.totalProjectQuote, model)).append("\n");

        tvResultsReport.setText(sb.toString());
    }

    private void appendStockText(StringBuilder sb, ProjectModel.StockResult sr) {
        sb.append(sr.roleTitle).append(" - ").append(sr.profileDesc).append("\n");
        sb.append(String.format(Locale.US, "  Tramos a comprar: %d (%s)\n",
                sr.stockBarsNeeded, LocalizationHelper.formatMoney(sr.purchaseCost, model)));
        sb.append("  ").append(sr.leftoverText).append("\n");
    }

    /** PDF de Taller: primero se abre el editor de cotas y, al aceptar, se genera el PDF con esas cotas. */
    private void exportAndSharePdf(boolean includePrices) {
        try {
            recalculateAll();
            final List<GapDimensions.Gap> auto = GapDimensions.compute(model);
            CotaEditorDialog.show(this, model, auto, edited -> generateWorkshopPdf(includePrices, edited));
        } catch (Exception e) {
            Toast.makeText(this, "Error abriendo el editor de cotas: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void generateWorkshopPdf(boolean includePrices, List<GapDimensions.Gap> editedGaps) {
        try {
            model.pdfGaps = editedGaps;
            File plano = BlueprintPdfExporter.exportBlueprint(this, model, includePrices);
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", plano);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("application/pdf");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Compartir o Imprimir PDF de Taller"));
        } catch (Exception e) {
            Toast.makeText(this, "Error generando PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
        } finally {
            model.pdfGaps = null;
            model.pdfOvDims = null;
            model.pdfGapsSide = null;
            model.pdfGapsBack = null;
            model.pdfGapsTop = null;
        }
    }

    private void exportBasicOnly() {
        try {
            recalculateAll();
            File basico = BasicPdfExporter.exportBasic(this, model);
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", basico);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("application/pdf");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Compartir PDF de Cliente"));
        } catch (Exception e) {
            Toast.makeText(this, "Error generando PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void showSettingsDialog() {
        final CompanyProfile cp = CompanyProfile.load(this);
        pendingLogo = null;
        pendingLogoRemoved = false;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(10), dp(20), dp(6));

        TextView tvLogo = new TextView(this);
        tvLogo.setText("Logo (sale en los 2 PDF)");
        root.addView(tvLogo);

        dlgLogoPreview = new ImageView(this);
        dlgLogoPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        dlgLogoPreview.setBackgroundColor(0x22888888);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(120), dp(120));
        lp.topMargin = dp(6);
        dlgLogoPreview.setLayoutParams(lp);
        if (cp.logo != null) dlgLogoPreview.setImageBitmap(cp.logo);
        root.addView(dlgLogoPreview);

        Button pick = new Button(this);
        pick.setText("Buscar logo en mi almacenamiento");
        pick.setOnClickListener(v -> logoPicker.launch("image/*"));
        root.addView(pick);

        Button remove = new Button(this);
        remove.setText("Quitar logo");
        remove.setOnClickListener(v -> {
            pendingLogo = null;
            pendingLogoRemoved = true;
            dlgLogoPreview.setImageDrawable(null);
        });
        root.addView(remove);

        final EditText etName = new EditText(this);
        etName.setHint("Nombre de la empresa");
        etName.setSingleLine(true);
        etName.setText(cp.name);
        root.addView(etName);

        final EditText etSlogan = new EditText(this);
        etSlogan.setHint("Eslogan");
        etSlogan.setSingleLine(true);
        etSlogan.setText(cp.slogan);
        root.addView(etSlogan);

        final EditText etPhone = new EditText(this);
        etPhone.setHint("Teléfono");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        etPhone.setSingleLine(true);
        etPhone.setText(cp.phone);
        root.addView(etPhone);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);

        new AlertDialog.Builder(this)
                .setTitle("Configuración")
                .setView(sv)
                .setPositiveButton("Guardar", (d, w) -> {
                    CompanyProfile.saveText(this, etName.getText().toString(),
                            etSlogan.getText().toString(), etPhone.getText().toString());
                    if (pendingLogo != null) {
                        CompanyProfile.saveLogo(this, pendingLogo);
                    } else if (pendingLogoRemoved) {
                        CompanyProfile.deleteLogo(this);
                    }
                    Toast.makeText(this, "Configuración guardada", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancelar", null)
                .setOnDismissListener(d -> dlgLogoPreview = null)
                .show();
    }

    // ------------------------------------------------------------------
    // Aviso de uso al abrir la app (si no se acepta, la app se cierra)
    // ------------------------------------------------------------------

    private static final String DISCLAIMER =
            "Esta aplicación es una herramienta de apoyo MERAMENTE ILUSTRATIVA. Sirve para visualizar diseños y para "
                    + "facilitar la distribución, el corte y el cálculo aproximado de materiales y costos.\n\n"
                    + "• NO sustituye el trabajo, el cálculo ni la revisión de un arquitecto, ingeniero estructural u otro "
                    + "profesional certificado.\n"
                    + "• NO realiza cálculos estructurales, de cargas ni de seguridad, y no garantiza el cumplimiento de "
                    + "reglamentos de construcción, normas oficiales ni códigos locales.\n"
                    + "• Las medidas, cortes, ángulos, cantidades y costos que muestra son aproximados y deben verificarse "
                    + "en obra antes de cortar, fabricar o instalar.\n"
                    + "• En escaleras, barandales, protecciones y cualquier elemento que cargue peso o proteja contra caídas, "
                    + "consulte a un profesional calificado y respete la normativa de su localidad.\n"
                    + "• El diseño final, la fabricación, la instalación, el uso de herramientas, la seguridad de las "
                    + "personas y la construcción son responsabilidad exclusiva del usuario y de quien realice el trabajo.\n\n"
                    + "El desarrollador y los distribuidores de esta aplicación no serán responsables por errores u omisiones "
                    + "en la información, ni por daños materiales, lesiones, pérdidas económicas o cualquier otra "
                    + "consecuencia derivada del uso de la aplicación o de los documentos que genera.\n\n"
                    + "Al tocar \"Acepto\" usted declara haber leído, entendido y aceptado estas condiciones. "
                    + "Si no las acepta, la aplicación se cerrará.";

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("aviso_ok", disclaimerOk);
    }

    private void showDisclaimer() {
        TextView tv = new TextView(this);
        tv.setText(DISCLAIMER);
        tv.setTextSize(13f);
        tv.setPadding(dp(20), dp(12), dp(20), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Aviso importante y términos de uso")
                .setView(sv)
                .setCancelable(false)
                .setPositiveButton("Acepto", (d, w) -> disclaimerOk = true)
                .setNegativeButton("No acepto (cerrar)", (d, w) -> finishAffinity())
                .create();
        dlg.setCanceledOnTouchOutside(false);
        dlg.show();
    }

    // ------------------------------------------------------------------
    // Gestor de proyectos
    // ------------------------------------------------------------------

    private interface ProjectPick {
        void picked(ProjectStore.Project p);
    }

    private void refreshActiveProject() {
        ProjectStore.Project p = ProjectStore.active(this);
        tvActiveProject.setText(p == null
                ? "Proyecto activo: ninguno (los botones de PDF de arriba siguen sirviendo para diseños sueltos)"
                : String.format(Locale.US, "Proyecto activo: %s  (%d diseño(s) guardado(s))", p.name, p.designNames.size()));
    }

    private EditText dialogField(String hint, String text) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setSingleLine(true);
        et.setText(text);
        et.setSelectAllOnFocus(true);
        return et;
    }

    private View padded(View v) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(8), dp(20), dp(4));
        wrap.addView(v);
        return wrap;
    }

    /** Crea un proyecto nuevo con nombre y lo deja como activo; luego corre 'after' (puede ser null). */
    private void newProjectDialog(ProjectPick after) {
        final EditText et = dialogField("Nombre del proyecto", "");
        new AlertDialog.Builder(this)
                .setTitle("Nuevo proyecto")
                .setView(padded(et))
                .setPositiveButton("Crear", (d, w) -> {
                    String name = et.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(this, "Escribe un nombre para el proyecto", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (ProjectStore.nameExists(this, name)) {
                        Toast.makeText(this, "Ya existe un proyecto con ese nombre", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        ProjectStore.Project p = ProjectStore.create(this, name);
                        ProjectStore.setActive(this, p);
                        refreshActiveProject();
                        Toast.makeText(this, "Proyecto creado: " + name, Toast.LENGTH_SHORT).show();
                        if (after != null && p != null) after.picked(p);
                    } catch (Exception e) {
                        Toast.makeText(this, "No se pudo crear el proyecto: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    /** Lista de proyectos guardados para elegir uno. */
    private void pickProjectDialog(String title, ProjectPick onPick) {
        final List<ProjectStore.Project> list = ProjectStore.list(this);
        if (list.isEmpty()) {
            Toast.makeText(this, "Aún no hay proyectos. Crea uno con \"Nuevo proyecto\".", Toast.LENGTH_LONG).show();
            return;
        }
        String[] items = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            ProjectStore.Project p = list.get(i);
            items[i] = String.format(Locale.US, "%s  (%d diseño(s))", p.name, p.designNames.size());
        }
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(items, (d, which) -> onPick.picked(list.get(which)))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    /** Guarda el diseño actual (con nombre) dentro del proyecto activo. */
    private void saveDesignToProject() {
        ProjectStore.Project p = ProjectStore.active(this);
        if (p == null) {
            Toast.makeText(this, "Primero crea o elige el proyecto donde se guardará el diseño", Toast.LENGTH_LONG).show();
            if (ProjectStore.list(this).isEmpty()) {
                newProjectDialog(np -> askDesignName(np));
            } else {
                pickProjectDialog("¿En qué proyecto se guarda el diseño?", np -> {
                    ProjectStore.setActive(this, np);
                    refreshActiveProject();
                    askDesignName(np);
                });
            }
            return;
        }
        askDesignName(p);
    }

    private void askDesignName(ProjectStore.Project p) {
        final EditText et = dialogField("Nombre del diseño", "Diseño " + (p.designNames.size() + 1));
        new AlertDialog.Builder(this)
                .setTitle("Guardar diseño en \"" + p.name + "\"")
                .setView(padded(et))
                .setPositiveButton("Guardar", (d, w) -> {
                    String name = et.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(this, "Escribe un nombre para el diseño", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        recalculateAll();
                        boolean replaced = ProjectStore.saveDesign(p, name, model);
                        refreshActiveProject();
                        Toast.makeText(this, (replaced ? "Diseño reemplazado: " : "Diseño guardado: ") + name
                                + " (" + p.name + ")", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "No se pudo guardar el diseño: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    /** Genera de golpe el PDF de Taller y el PDF de Cliente del proyecto (hojas de cada diseño) y los comparte. */
    private void exportProjectPdfs(ProjectStore.Project p) {
        try {
            List<Object[]> designs = ProjectStore.loadDesigns(p);
            if (designs.isEmpty()) {
                Toast.makeText(this, "Este proyecto no tiene diseños guardados", Toast.LENGTH_LONG).show();
                return;
            }
            CompanyProfile co = CompanyProfile.load(this);
            android.graphics.pdf.PdfDocument taller = new android.graphics.pdf.PdfDocument();
            android.graphics.pdf.PdfDocument cliente = new android.graphics.pdf.PdfDocument();
            int pt = 1;
            int pc = 1;
            for (Object[] d : designs) {
                ProjectModel dm = (ProjectModel) d[1];
                dm.projectName = p.name + " — " + d[0];
                pt = BlueprintPdfExporter.writePages(taller, pt, co, dm, true);
                pc = BasicPdfExporter.writePages(cliente, pc, co, dm, true);
            }
            // Hoja final del PDF de cliente: modificaciones en obra (a mano), firma del herrero y conformidad de entrega.
            ProjectModel firstDm = (ProjectModel) designs.get(0)[1];
            pc = BasicPdfExporter.writeChangesPage(cliente, pc, co, p.name, firstDm.workshopName);
            String base = ProjectStore.safeName(p.name);
            File fT = BasicPdfExporter.saveDoc(this, taller, "Proyecto_" + base + "_Taller_");
            File fC = BasicPdfExporter.saveDoc(this, cliente, "Proyecto_" + base + "_Cliente_");
            ArrayList<Uri> uris = new ArrayList<>();
            uris.add(FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", fT));
            uris.add(FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", fC));
            Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
            intent.setType("application/pdf");
            intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Compartir PDFs del proyecto (Taller y Cliente)"));
        } catch (Exception e) {
            Toast.makeText(this, "Error generando los PDF del proyecto: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private double parseDouble(EditText et, double fallback) {
        try {
            String s = et.getText().toString().trim();
            if (s.isEmpty()) return fallback;
            return Double.parseDouble(s);
        } catch (Exception e) {
            return fallback;
        }
    }
}
