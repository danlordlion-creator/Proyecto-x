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
    private LinearLayout llAltBlock;
    private Spinner spAltTemplate, spAltMaterial, spAltProfile, spAltGauge;
    private EditText etAltPrice;
    private LinearLayout llSoleraBlock;
    private Spinner spSoleraType, spSoleraSize, spSoleraGauge;
    private EditText etSoleraPrice;
    private Button btnSolera, btnSoleraDistMinus, btnSoleraDistPlus;
    private TextView tvSoleraDist;
    /** El cambio de la lista "Barrote diseno interior" lo hizo el codigo (no la persona). */
    private boolean ignoreBrushPick = false;
    private int lastInfillPos = 0;
    /** true cuando la persona ya eligio a mano el material alterno (si no, se propone el tipo contrario). */
    private boolean altCustom = false;

    private Spinner spLanguage, spUnitSystem, spCurrency;
    private Spinner spShape, spFrameMaterial, spFrameProfile, spFrameGauge;
    private Spinner spInfillType, spInfillMaterial, spInfillProfile, spInfillGauge;
    private EditText etWidthCm, etHeightCm, etFrameGauge, etFrameStockLen, etFrameStockPrice;
    private EditText etInfillPrice, etHubDiameter, etKerfMm, etMinScrapCm, etConsumables, etLaborCost, etPaintCost;
    private CheckBox cbOuterMeasure, cbMitreCut, cbFrameEdgeOn, cbSecondDirection, cbShowCenterHub;

    private boolean syncingInputs = false;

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
        final List<MaterialCatalog.Category> cats;
        final Spinner spType;
        final Spinner spSize;
        final Spinner spGauge;
        final EditText etFree;
        int typeIdx;
        int sizeIdx;
        int gaugeIdx;
        /** Se avisa cuando la persona cambia una lista (no cuando se cambia por codigo). */
        Runnable onUserPick;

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

        MaterialPicker(List<MaterialCatalog.Category> catList, Spinner type, Spinner size, Spinner gauge, EditText free,
                       int typeIndex, int sizeIndex, int gaugeIndex) {
            cats = catList;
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
    private MaterialPicker soleraPicker;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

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
        llAltBlock = findViewById(R.id.llAltBlock);
        spAltTemplate = findViewById(R.id.spAltTemplate);
        spAltMaterial = findViewById(R.id.spAltMaterial);
        spAltProfile = findViewById(R.id.spAltProfile);
        spAltGauge = findViewById(R.id.spAltGauge);
        etAltPrice = findViewById(R.id.etAltPrice);
        llSoleraBlock = findViewById(R.id.llSoleraBlock);
        spSoleraType = findViewById(R.id.spSoleraType);
        spSoleraSize = findViewById(R.id.spSoleraSize);
        spSoleraGauge = findViewById(R.id.spSoleraGauge);
        etSoleraPrice = findViewById(R.id.etSoleraPrice);
        btnSolera = findViewById(R.id.btnSolera);
        btnSoleraDistMinus = findViewById(R.id.btnSoleraDistMinus);
        btnSoleraDistPlus = findViewById(R.id.btnSoleraDistPlus);
        tvSoleraDist = findViewById(R.id.tvSoleraDist);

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
        cbFrameEdgeOn = findViewById(R.id.cbFrameEdgeOn);
        cbSecondDirection = findViewById(R.id.cbSecondDirection);
        cbShowCenterHub = findViewById(R.id.cbShowCenterHub);

        setupLocaleAndUnitsSpinners();
        setupSpinners();
        setupLiveTextWatchers();
        setupButtons();
        recalculateAll();
    }

    private ProjectModel.CustomStroke activeStroke() {
        if (model.customStrokes.isEmpty()) return null;
        int idx = (model.activeStrokeIndex >= 0 && model.activeStrokeIndex < model.customStrokes.size())
                ? model.activeStrokeIndex : model.customStrokes.size() - 1;
        return model.customStrokes.get(idx);
    }

    private void syncStrokeControls() {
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
        btnToggleBrush.setText(workshop3DView.isBrushMode() ? "Pincel: ON" : "Pincel: OFF");
        btnDeletePost.setText(workshop3DView.isDeletePostMode() ? "Borrando: ON" : "Borrar Poste");

        btnPostMode.setText(model.brushPostMode == 0 ? "Poste: Largo"
                : (model.brushPostMode == 1 ? "Poste: Corto" : "Poste: Corto interc."));
        btnBrushAlt.setText(model.brushAltOn ? "Interc. material: ON" : "Interc. material: OFF");
        boolean shortActive = s != null && s.postMode != 0;
        tvShortLen.setText(shortActive
                ? LocalizationHelper.formatShortLength(shortLenOf(s), model.unitSystem) : "—");
        btnShortMinus.setAlpha(shortActive ? 1f : 0.4f);
        btnShortPlus.setAlpha(shortActive ? 1f : 0.4f);

        btnSolera.setText(workshop3DView.isSoleraMode() ? "Dibujar solera: ON" : "Dibujar solera: OFF");
        ProjectModel.SoleraSpec sol = model.soleras.isEmpty() ? null : model.soleras.get(model.soleras.size() - 1);
        tvSoleraDist.setText(sol == null ? "—"
                : LocalizationHelper.formatShortLength(sol.distCm, model.unitSystem));
        btnSoleraDistMinus.setAlpha(sol != null ? 1f : 0.4f);
        btnSoleraDistPlus.setAlpha(sol != null ? 1f : 0.4f);
    }

    /** Largo actual (cm) de los postes cortos de un grupo (igual que el que usa el motor si aun no se define). */
    private double shortLenOf(ProjectModel.CustomStroke s) {
        if (s.shortLenCm > 0.0) return s.shortLenCm;
        return 1.0;
    }

    /** Paso del control de tamano de postes cortos: 1 cm por toque. */
    private double shortStepCm() {
        return 1.0;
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
                double hubCm = LocalizationHelper.toCmFromInput(parseDouble(etHubDiameter, 0.0), prev);
                double scrapCm = LocalizationHelper.toCmFromInput(parseDouble(etMinScrapCm, 25.0), prev);

                model.unitSystem = next;
                syncingInputs = true;
                etWidthCm.setText(String.format(Locale.US, "%.1f", LocalizationHelper.fromCmToInput(wCm, next)));
                etHeightCm.setText(String.format(Locale.US, "%.1f", LocalizationHelper.fromCmToInput(hCm, next)));
                etHubDiameter.setText(String.format(Locale.US, "%.1f", LocalizationHelper.fromCmToInput(hubCm, next)));
                etMinScrapCm.setText(String.format(Locale.US, "%.1f", LocalizationHelper.fromCmToInput(scrapCm, next)));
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
        etLaborCost.addTextChangedListener(liveWatcher);
        etConsumables.addTextChangedListener(liveWatcher);
        etPaintCost.addTextChangedListener(liveWatcher);
        etAltPrice.addTextChangedListener(liveWatcher);
        etHubDiameter.addTextChangedListener(liveWatcher);
        etFrameGauge.addTextChangedListener(liveWatcher);
    }

    private void setupSpinners() {
        String[] shapes = new String[]{
                ProjectModel.ShapeType.RECTANGLE.label,
                ProjectModel.ShapeType.HEXAGON.label,
                ProjectModel.ShapeType.OCTAGON.label,
                ProjectModel.ShapeType.DOOR3.label,
                ProjectModel.ShapeType.CIRCLE.label
        };
        spShape.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, shapes));

        String[] infills = new String[]{
                ProjectModel.InfillType.VERTICAL.label,
                ProjectModel.InfillType.HORIZONTAL.label,
                ProjectModel.InfillType.DIAGONAL.label,
                ProjectModel.InfillType.CROSS_HV.label,
                ProjectModel.InfillType.CROSS_X.label,
                ProjectModel.InfillType.PIZZA_RADIAL.label,
                ProjectModel.InfillType.CUSTOM_BRUSH.label,
                ProjectModel.InfillType.NONE.label,
                "Cuadrícula horizontal (Sentido 1 + Sentido 2)",
                "Cuadrícula en diagonal (Sentido 1 + Sentido 2)"
        };
        spInfillType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, infills));

        // Marco: por defecto PTR Rectangular 2" x 1" Cal. 16 (igual que antes). Relleno: PTR Cuadrado 1" x 1" Cal. 18.
        int fCat = MaterialCatalog.categoryIndex("Perfil Rectangular (PTR)");
        int fSize = MaterialCatalog.sizeIndex(MaterialCatalog.CATEGORIES.get(fCat), "2\" x 1\"");
        int fGauge = MaterialCatalog.gaugeIndexStartingWith(
                MaterialCatalog.CATEGORIES.get(fCat).sizes.get(fSize), "Cal. 16 ");
        framePicker = new MaterialPicker(MaterialCatalog.mainCategories(), spFrameMaterial, spFrameProfile, spFrameGauge, etFrameGauge,
                fCat, fSize, fGauge);

        int iCat = MaterialCatalog.categoryIndex("PTR Cuadrado");
        int iSize = MaterialCatalog.sizeIndex(MaterialCatalog.CATEGORIES.get(iCat), "1\" x 1\"");
        int iGauge = MaterialCatalog.gaugeIndexStartingWith(
                MaterialCatalog.CATEGORIES.get(iCat).sizes.get(iSize), "Cal. 18 ");
        infillPicker = new MaterialPicker(MaterialCatalog.mainCategories(), spInfillMaterial, spInfillProfile, spInfillGauge, null,
                iCat, iSize, iGauge);

        // Material alterno (segundo material del pincel intercalado y de las plantillas A / B).
        // Por defecto se propone el tipo contrario al material de relleno (cuadrado <-> redondo).
        int[] altDef = MaterialCatalog.complementOf(infillPicker.size());
        int altSize = altDef[1];
        int altGauge = MaterialCatalog.matchGauge(MaterialCatalog.CATEGORIES.get(altDef[0]).sizes.get(altSize),
                infillPicker.gauge().label);
        altPicker = new MaterialPicker(MaterialCatalog.CATEGORIES, spAltMaterial, spAltProfile, spAltGauge, null, altDef[0], altSize, altGauge);
        altPicker.onUserPick = () -> altCustom = true;

        // Soleras: su propia medida y grosor (catalogo exclusivo de materiales intercalados).
        List<MaterialCatalog.Category> soleraCats = MaterialCatalog.soleraCategories();
        soleraPicker = new MaterialPicker(soleraCats, spSoleraType, spSoleraSize, spSoleraGauge, null,
                0, MaterialCatalog.soleraDefaultSize(soleraCats.get(0)), 0);

        spAltTemplate.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{
                "Sin intercalar",
                "Plantilla A: redondo al centro, cuadrado a cada lado",
                "Plantilla B: cuadrado al centro, redondo a cada lado"}));
        spAltTemplate.setOnItemSelectedListener(new SimpleSelect() {
            @Override
            void picked(int pos) {
                if (syncingInputs) return;
                int prev = model.altTemplate;
                if (pos == prev) return;
                if (pos != 0 && prev == 0) {
                    // Arranca con el material del centro y uno distinto a cada lado (3 piezas); luego sube de 2 en 2.
                    model.infillCount = 3;
                    tvBarCount.setText("3");
                    if (model.enableSecondDirection) {
                        model.secondCount = 3;
                        tvSecondCount.setText("3");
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
                if (parent == spInfillType && position == 6) {
                    lastInfillPos = 6;
                    if (ignoreBrushPick) {
                        // Lo cambio el codigo (Borrar Poste / Pincel): no se vuelve a cambiar de modo.
                        ignoreBrushPick = false;
                        recalculateAll();
                    } else {
                        enableBrush(true);
                    }
                    return;
                }
                if (parent == spInfillType && position == 3 && model.infillType != ProjectModel.InfillType.CROSS_HV) {
                    // Cruz: arranca con 1 vertical y 1 horizontal (la cruz de siempre); con + / - de
                    // Sentido 1 y Sentido 2 se agregan o quitan barrotes repartidos parejo.
                    model.infillCount = 1;
                    model.secondCount = 1;
                    tvBarCount.setText("1");
                    tvSecondCount.setText("1");
                }
                if (parent == spInfillType && position == 4 && lastInfillPos != 4) {
                    // Equis: arranca con la X de siempre; con Sentido 1 / Sentido 2 se agregan diagonales.
                    model.infillCount = 1;
                    model.secondCount = 1;
                    tvBarCount.setText("1");
                    tvSecondCount.setText("1");
                }
                if (parent == spInfillType && (position == 8 || position == 9) && lastInfillPos != position) {
                    // Cuadriculas: arrancan con 3 y 3; Sentido 1 / Sentido 2 ajustan la luz.
                    model.infillCount = 3;
                    model.secondCount = 3;
                    tvBarCount.setText("3");
                    tvSecondCount.setText("3");
                    cbSecondDirection.setChecked(true);
                }
                if (parent == spInfillType) lastInfillPos = position;
                recalculateAll();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        };

        spShape.setOnItemSelectedListener(recalcListener);
        spInfillType.setOnItemSelectedListener(recalcListener);
    }

    private void enableBrush(boolean on) {
        if (on && spInfillType.getSelectedItemPosition() != 6) {
            ignoreBrushPick = true;
            spInfillType.setSelection(6);
        }
        workshop3DView.setBrushMode(on, this::recalculateAll);
        recalculateAll();
    }

    private void toggleDeletePostMode() {
        boolean next = !workshop3DView.isDeletePostMode();
        if (next && spInfillType.getSelectedItemPosition() != 6) {
            ignoreBrushPick = true;
            spInfillType.setSelection(6);
        }
        workshop3DView.setDeletePostMode(next, this::recalculateAll);
        recalculateAll();
    }

    private void setupButtons() {
        findViewById(R.id.btnView2D).setOnClickListener(v -> {
            workshop3DView.setDeletePostMode(false, null);
            workshop3DView.setSoleraMode(false, null);
            enableBrush(false);
            workshop3DView.setPresetView(0f, 0f);
        });
        findViewById(R.id.btnView3D).setOnClickListener(v -> {
            workshop3DView.setDeletePostMode(false, null);
            workshop3DView.setSoleraMode(false, null);
            enableBrush(false);
            workshop3DView.setPresetView(-24f, 32f);
        });
        findViewById(R.id.btnViewEdge).setOnClickListener(v -> {
            workshop3DView.setDeletePostMode(false, null);
            workshop3DView.setSoleraMode(false, null);
            enableBrush(false);
            workshop3DView.setPresetView(-12f, 75f);
        });

        btnToggleBrush.setOnClickListener(v -> enableBrush(!workshop3DView.isBrushMode()));
        btnDeletePost.setOnClickListener(v -> toggleDeletePostMode());

        findViewById(R.id.btnClearBrush).setOnClickListener(v -> {
            model.customStrokes.clear();
            model.activeStrokeIndex = -1;
            model.brushTiltAdjustDeg = 0.0;
            model.soleras.clear();
            workshop3DView.setSoleraMode(false, null);
            workshop3DView.setDeletePostMode(false, null);
            recalculateAll();
        });

        findViewById(R.id.btnStrokeMinus).setOnClickListener(v -> {
            ProjectModel.CustomStroke s = activeStroke();
            // Pincel intercalado: la cantidad sube y baja de 2 en 2 (centro + uno distinto a cada lado).
            int step = (s != null && s.altMaterial) ? 2 : 1;
            if (s != null && s.copies > 1) {
                s.copies = Math.max(1, s.copies - step);
                s.skippedIndices.clear();
                recalculateAll();
            }
        });

        findViewById(R.id.btnStrokePlus).setOnClickListener(v -> {
            ProjectModel.CustomStroke s = activeStroke();
            if (s != null) {
                int step = s.altMaterial ? 2 : 1;
                int cap = Math.max(1, Math.min(40, model.maxAllowedCopiesForActiveStroke));
                if (s.copies + step <= cap) {
                    s.copies += step;
                    s.skippedIndices.clear();
                    recalculateAll();
                } else {
                    Toast.makeText(this,
                            "Límite alcanzado: no cabe otro poste con mínimo 1.0 cm de luz libre.",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

        findViewById(R.id.btnTiltMinus).setOnClickListener(v -> {
            ProjectModel.CustomStroke s = activeStroke();
            if (s != null) {
                s.angleOffsetDeg = Math.max(-75.0, s.angleOffsetDeg - 5.0);
            } else {
                model.brushTiltAdjustDeg = Math.max(-75.0, model.brushTiltAdjustDeg - 5.0);
            }
            recalculateAll();
        });

        findViewById(R.id.btnTiltPlus).setOnClickListener(v -> {
            ProjectModel.CustomStroke s = activeStroke();
            if (s != null) {
                s.angleOffsetDeg = Math.min(75.0, s.angleOffsetDeg + 5.0);
            } else {
                model.brushTiltAdjustDeg = Math.min(75.0, model.brushTiltAdjustDeg + 5.0);
            }
            recalculateAll();
        });

        findViewById(R.id.btnMinusBar).setOnClickListener(v -> {
            // Con plantilla A / B (intercalado) las cantidades suben y bajan de 2 en 2 (minimo 1).
            int step = model.altTemplate != 0 ? 2 : 1;
            int min = model.altTemplate != 0 ? 1 : 0;
            if (model.infillCount > min) {
                model.infillCount = Math.max(min, model.infillCount - step);
                tvBarCount.setText(String.valueOf(model.infillCount));
                recalculateAll();
            }
        });

        findViewById(R.id.btnPlusBar).setOnClickListener(v -> {
            int step = model.altTemplate != 0 ? 2 : 1;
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
                if (spacedType && model.infillCount > 1 && model.clearSpacingCm < 1.0) {
                    model.infillCount = Math.max(1, model.infillCount - step);
                    tvBarCount.setText(String.valueOf(model.infillCount));
                    recalculateAll();
                    Toast.makeText(this, "Ya no caben más barrotes: la luz libre mínima es 1 cm",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

        findViewById(R.id.btnMinusSecond).setOnClickListener(v -> {
            int step = model.altTemplate != 0 ? 2 : 1;
            int min = model.altTemplate != 0 ? 1 : 0;
            if (model.secondCount > min) {
                model.secondCount = Math.max(min, model.secondCount - step);
                tvSecondCount.setText(String.valueOf(model.secondCount));
                cbSecondDirection.setChecked(true);
                recalculateAll();
            }
        });

        findViewById(R.id.btnPlusSecond).setOnClickListener(v -> {
            int step = model.altTemplate != 0 ? 2 : 1;
            if (model.secondCount < 40) {
                model.secondCount += step;
                tvSecondCount.setText(String.valueOf(model.secondCount));
                cbSecondDirection.setChecked(true);
                recalculateAll();

                // Igual que en Sentido 1: si ya no cabe con 1 cm de luz libre, se regresa a la cantidad anterior.
                boolean gridType = model.infillType == ProjectModel.InfillType.VERTICAL
                        || model.infillType == ProjectModel.InfillType.HORIZONTAL
                        || model.infillType == ProjectModel.InfillType.CROSS_HV;
                if (gridType && model.secondCount > 1 && model.clearSpacingSecondCm > 0.0
                        && model.clearSpacingSecondCm < 1.0) {
                    model.secondCount = Math.max(1, model.secondCount - step);
                    tvSecondCount.setText(String.valueOf(model.secondCount));
                    recalculateAll();
                    Toast.makeText(this, "Ya no caben más barrotes en Sentido 2: la luz libre mínima es 1 cm",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

        btnPostMode.setOnClickListener(v -> {
            model.brushPostMode = (model.brushPostMode + 1) % 3;
            if (!workshop3DView.isBrushMode()) enableBrush(true);
            else recalculateAll();
            String msg = model.brushPostMode == 0
                    ? "Postes largos (de pared a pared). Dibuja un trazo para definir orientación y distribución."
                    : (model.brushPostMode == 1
                    ? "Postes cortos: dibuja uno para definir orientación y distribución; el tamaño se ajusta con - / +."
                    : "Cortos intercalados con largos: dibuja uno; el tamaño de los cortos se ajusta con - / +.");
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

        btnShortMinus.setOnClickListener(v -> changeShortLen(-1));
        btnShortPlus.setOnClickListener(v -> changeShortLen(1));

        btnSolera.setOnClickListener(v -> {
            boolean next = !workshop3DView.isSoleraMode();
            if (next) {
                boolean anyShort = false;
                for (ProjectModel.CustomStroke st : model.customStrokes) {
                    if (st.postMode != 0) anyShort = true;
                }
                if (!anyShort) {
                    Toast.makeText(this, "Primero dibuja un grupo de postes cortos", Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            workshop3DView.setSoleraMode(next, () -> {
                if (!workshop3DView.lastSoleraOk) {
                    Toast.makeText(this, "Dibuja la solera cruzando los postes cortos", Toast.LENGTH_SHORT).show();
                }
                recalculateAll();
            });
            if (next) {
                Toast.makeText(this, "Dibuja la solera atravesando los postes cortos, en el punto exacto que quieras",
                        Toast.LENGTH_LONG).show();
            }
            recalculateAll();
        });
        btnSoleraDistMinus.setOnClickListener(v -> changeSoleraDist(-1));
        btnSoleraDistPlus.setOnClickListener(v -> changeSoleraDist(1));

        cbOuterMeasure.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbMitreCut.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbFrameEdgeOn.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbSecondDirection.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbShowCenterHub.setOnCheckedChangeListener((b, c) -> recalculateAll());

        Button btnRecalc = findViewById(R.id.btnRecalculate);
        btnRecalc.setOnClickListener(v -> recalculateAll());

        findViewById(R.id.btnSettings).setOnClickListener(v -> showSettingsDialog());
        findViewById(R.id.btnPdfBasic).setOnClickListener(v -> exportBasicOnly());
        findViewById(R.id.btnPdfWorkshop).setOnClickListener(v -> exportAndSharePdf(true));
    }

    /** Aumenta (+1) o disminuye (-1) el tamano de los postes cortos del grupo activo. */
    private void changeShortLen(int dir) {
        ProjectModel.CustomStroke s = activeStroke();
        if (s == null || s.postMode == 0) {
            Toast.makeText(this, "Dibuja o elige un grupo de postes cortos para cambiar su tamaño",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        double max = Math.max(10.0, Math.hypot(model.innerWidthCm, model.innerHeightCm));
        s.shortLenCm = Math.max(1.0, Math.min(max, shortLenOf(s) + dir * shortStepCm()));
        recalculateAll();
    }

    /** Distancia al marco: 1 cm por toque, solo para el ultimo par de soleras dibujado (el "turno"). */
    private void changeSoleraDist(int dir) {
        if (model.soleras.isEmpty()) {
            Toast.makeText(this, "Dibuja una solera sobre postes cortos primero", Toast.LENGTH_SHORT).show();
            return;
        }
        ProjectModel.SoleraSpec s = model.soleras.get(model.soleras.size() - 1);
        s.distCm = Math.max(s.minDistCm, Math.min(s.maxDistCm, s.distCm + dir * 1.0));
        recalculateAll();
    }

    /** La seccion de soleras se ve cuando hay postes cortos o soleras dibujadas. */
    private boolean soleraInUse() {
        if (!model.soleras.isEmpty()) return true;
        for (ProjectModel.CustomStroke st : model.customStrokes) {
            if (st.postMode != 0) return true;
        }
        return false;
    }

    /** Si hay que usar el material alterno (pincel intercalado, plantilla o grupos ya dibujados con el). */
    private boolean altInUse() {
        if (model.brushAltOn || model.altTemplate != 0) return true;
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
        else model.shape = ProjectModel.ShapeType.CIRCLE;

        int iIdx = spInfillType.getSelectedItemPosition();
        if (iIdx == 0) model.infillType = ProjectModel.InfillType.VERTICAL;
        else if (iIdx == 1) model.infillType = ProjectModel.InfillType.HORIZONTAL;
        else if (iIdx == 2) model.infillType = ProjectModel.InfillType.DIAGONAL;
        else if (iIdx == 3) model.infillType = ProjectModel.InfillType.CROSS_HV;
        else if (iIdx == 4) model.infillType = ProjectModel.InfillType.CROSS_X;
        else if (iIdx == 5) model.infillType = ProjectModel.InfillType.PIZZA_RADIAL;
        else if (iIdx == 6) model.infillType = ProjectModel.InfillType.CUSTOM_BRUSH;
        else if (iIdx == 8) model.infillType = ProjectModel.InfillType.HORIZONTAL;
        else if (iIdx == 9) model.infillType = ProjectModel.InfillType.DIAGONAL;
        else model.infillType = ProjectModel.InfillType.NONE;

        MaterialCatalog.Size fp = framePicker.size();
        model.frameProfileName = fp.profileName;
        model.frameSideAIn = fp.sideAIn;
        model.frameSideBIn = fp.sideBIn;
        model.frameMaterialDesc = fp.pdfDesc;
        model.frameRound = fp.round;
        model.frameGauge = framePicker.gaugeText();

        MaterialCatalog.Size ip = infillPicker.size();
        model.infillProfileName = ip.profileName;
        model.infillSideAIn = ip.sideAIn;
        model.infillSideBIn = ip.sideBIn;
        model.infillMaterialDesc = ip.pdfDesc;
        model.infillRound = ip.round;
        model.infillGauge = infillPicker.gaugeText();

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
        model.altGauge = altPicker.gaugeText();
        model.altStockPrice = Math.max(0.0, parseDouble(etAltPrice, 240.0));
        model.altTemplate = spAltTemplate.getSelectedItemPosition();
        llAltBlock.setVisibility(altInUse() ? View.VISIBLE : View.GONE);

        MaterialCatalog.Size sp = soleraPicker.size();
        model.soleraProfileName = sp.profileName;
        model.soleraMaterialDesc = sp.pdfDesc;
        model.soleraGauge = soleraPicker.gaugeText();
        model.soleraFaceCm = sp.sideBIn * 2.54;
        model.soleraDepthCm = sp.sideAIn * 2.54;
        model.soleraStockPrice = Math.max(0.0, parseDouble(etSoleraPrice, 240.0));
        llSoleraBlock.setVisibility(soleraInUse() ? View.VISIBLE : View.GONE);

        double rawW = parseDouble(etWidthCm, 100.0);
        double rawH = parseDouble(etHeightCm, 100.0);
        model.widthCm = LocalizationHelper.toCmFromInput(rawW, model.unitSystem);
        model.heightCm = LocalizationHelper.toCmFromInput(rawH, model.unitSystem);

        model.isOuterMeasure = cbOuterMeasure.isChecked();
        model.frameMitreCut = cbMitreCut.isChecked();
        model.frameEdgeOn = cbFrameEdgeOn.isChecked();
        model.enableSecondDirection = cbSecondDirection.isChecked() || iIdx == 8 || iIdx == 9;
        model.showCenterHubCircle = cbShowCenterHub.isChecked();

        double rawStockLen = Math.max(0.5, parseDouble(etFrameStockLen, 6.0));
        model.frameStockLenM = (model.unitSystem == ProjectModel.UnitSystem.IMPERIAL)
                ? (rawStockLen * 30.48) / 100.0 : rawStockLen;

        model.frameStockPrice = Math.max(0.0, parseDouble(etFrameStockPrice, 380.0));
        model.infillStockLenM = model.frameStockLenM;
        model.infillStockPrice = Math.max(0.0, parseDouble(etInfillPrice, 240.0));

        model.centerHubDiameterCm = Math.max(0.0, LocalizationHelper.toCmFromInput(parseDouble(etHubDiameter, 0.0), model.unitSystem));
        model.kerfMm = Math.max(0.0, parseDouble(etKerfMm, 2.5));
        model.minUsableScrapCm = Math.max(0.0, LocalizationHelper.toCmFromInput(parseDouble(etMinScrapCm, 25.0), model.unitSystem));
        model.laborCost = Math.max(0.0, parseDouble(etLaborCost, 0.0));
        model.consumablesCost = Math.max(0.0, parseDouble(etConsumables, 0.0));
        model.paintCost = Math.max(0.0, parseDouble(etPaintCost, 0.0));

        GeometryEngine.calculate(model);
        if (model.countsClamped) {
            // Ya no cabian mas barrotes con 1 cm de luz libre: el motor dejo la cantidad maxima que si cabe.
            tvBarCount.setText(String.valueOf(model.infillCount));
            tvSecondCount.setText(String.valueOf(model.secondCount));
            Toast.makeText(this, "Se ajustó la cantidad: ya no caben más barrotes (luz libre mínima 1 cm)",
                    Toast.LENGTH_SHORT).show();
        }
        syncStrokeControls();
        workshop3DView.setModel(model);

        tvLiveBanner.setText(model.cornerAngleSummary + "\n" + model.spacingAdvisory);

        StringBuilder sb = new StringBuilder();
        sb.append("=== LISTA DE CORTES ===\n");
        for (ProjectModel.CutPiece cp : model.cutList) {
            sb.append(String.format(Locale.US, "• Nº %s | %dx %s | %s\n  %s\n",
                    (cp.label == null || cp.label.isEmpty()) ? "-" : cp.label,
                    cp.quantity, cp.profileName,
                    LocalizationHelper.formatLength(cp.lengthCm, model.unitSystem),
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
        if (model.soleraStockResult != null) {
            sb.append("\n");
            appendStockText(sb, model.soleraStockResult);
        }

        sb.append("\n=== RESUMEN DE COSTOS ===\n");
        sb.append("• Tramos de material: ").append(LocalizationHelper.formatMoney(model.totalPurchaseCost, model)).append("\n");
        sb.append("• Mano de obra:     ").append(LocalizationHelper.formatMoney(model.laborCost, model)).append("\n");
        sb.append("• Consumibles:      ").append(LocalizationHelper.formatMoney(model.consumablesCost, model)).append("\n");
        sb.append("• Pintura:          ").append(LocalizationHelper.formatMoney(model.paintCost, model)).append("\n");
        sb.append("• TOTAL GENERAL:    ").append(LocalizationHelper.formatMoney(model.totalProjectQuote, model)).append("\n");

        tvResultsReport.setText(sb.toString());
    }

    private void appendStockText(StringBuilder sb, ProjectModel.StockResult sr) {
        sb.append(sr.roleTitle).append(" - ").append(sr.profileDesc).append("\n");
        sb.append(String.format(Locale.US, "  Tramos a comprar: %d (%s)\n",
                sr.stockBarsNeeded, LocalizationHelper.formatMoney(sr.purchaseCost, model)));
        sb.append("  Sobrante útil: ").append(LocalizationHelper.formatShortLength(sr.usableScrapCm, model.unitSystem))
                .append(" | Merma: ").append(LocalizationHelper.formatShortLength(sr.wasteScrapCm, model.unitSystem)).append("\n");
        for (String layout : sr.barLayouts) {
            sb.append("  ").append(layout).append("\n");
        }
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
