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
        final Spinner spType;
        final Spinner spSize;
        final Spinner spGauge;
        final EditText etFree;
        int typeIdx;
        int sizeIdx;
        int gaugeIdx;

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
                    android.R.layout.simple_spinner_dropdown_item, MaterialCatalog.CATEGORIES));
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
                    recalculateAll();
                }
            });
            spGauge.setOnItemSelectedListener(new SimpleSelect() {
                @Override
                void picked(int pos) {
                    if (pos == gaugeIdx) return;
                    gaugeIdx = pos;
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
            return MaterialCatalog.CATEGORIES.get(typeIdx);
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
                ProjectModel.InfillType.NONE.label
        };
        spInfillType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, infills));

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

        AdapterView.OnItemSelectedListener recalcListener = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (syncingInputs) return;
                if (parent == spInfillType && position == 6) {
                    enableBrush(true);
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
        if (on) {
            syncingInputs = true;
            spInfillType.setSelection(6);
            syncingInputs = false;
        }
        workshop3DView.setBrushMode(on, this::recalculateAll);
        recalculateAll();
    }

    private void toggleDeletePostMode() {
        boolean next = !workshop3DView.isDeletePostMode();
        if (next) {
            syncingInputs = true;
            spInfillType.setSelection(6);
            syncingInputs = false;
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

        btnToggleBrush.setOnClickListener(v -> enableBrush(!workshop3DView.isBrushMode()));
        btnDeletePost.setOnClickListener(v -> toggleDeletePostMode());

        findViewById(R.id.btnClearBrush).setOnClickListener(v -> {
            model.customStrokes.clear();
            model.activeStrokeIndex = -1;
            model.brushTiltAdjustDeg = 0.0;
            workshop3DView.setDeletePostMode(false, null);
            recalculateAll();
        });

        findViewById(R.id.btnStrokeMinus).setOnClickListener(v -> {
            ProjectModel.CustomStroke s = activeStroke();
            if (s != null && s.copies > 1) {
                s.copies--;
                s.skippedIndices.clear();
                recalculateAll();
            }
        });

        findViewById(R.id.btnStrokePlus).setOnClickListener(v -> {
            ProjectModel.CustomStroke s = activeStroke();
            if (s != null) {
                int cap = Math.max(1, Math.min(40, model.maxAllowedCopiesForActiveStroke));
                if (s.copies < cap) {
                    s.copies++;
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
            if (model.infillCount > 0) {
                model.infillCount--;
                tvBarCount.setText(String.valueOf(model.infillCount));
                recalculateAll();
            }
        });

        findViewById(R.id.btnPlusBar).setOnClickListener(v -> {
            if (model.infillCount < 40) {
                model.infillCount++;
                tvBarCount.setText(String.valueOf(model.infillCount));
                recalculateAll();

                // Si ya no cabe con la luz libre minima (1 cm, igual que el pincel), los barrotes se
                // pegarian o encimarian y el diseno se veria "engordado": se regresa a la cantidad anterior.
                boolean spacedType = model.infillType == ProjectModel.InfillType.VERTICAL
                        || model.infillType == ProjectModel.InfillType.HORIZONTAL
                        || model.infillType == ProjectModel.InfillType.DIAGONAL
                        || model.infillType == ProjectModel.InfillType.CROSS_HV;
                if (spacedType && model.infillCount > 1 && model.clearSpacingCm < 1.0) {
                    model.infillCount--;
                    tvBarCount.setText(String.valueOf(model.infillCount));
                    recalculateAll();
                    Toast.makeText(this, "Ya no caben más barrotes: la luz libre mínima es 1 cm",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

        findViewById(R.id.btnMinusSecond).setOnClickListener(v -> {
            if (model.secondCount > 0) {
                model.secondCount--;
                tvSecondCount.setText(String.valueOf(model.secondCount));
                cbSecondDirection.setChecked(true);
                recalculateAll();
            }
        });

        findViewById(R.id.btnPlusSecond).setOnClickListener(v -> {
            if (model.secondCount < 40) {
                model.secondCount++;
                tvSecondCount.setText(String.valueOf(model.secondCount));
                cbSecondDirection.setChecked(true);
                recalculateAll();

                // Igual que en Sentido 1: si ya no cabe con 1 cm de luz libre, se regresa a la cantidad anterior.
                boolean gridType = model.infillType == ProjectModel.InfillType.VERTICAL
                        || model.infillType == ProjectModel.InfillType.HORIZONTAL
                        || model.infillType == ProjectModel.InfillType.CROSS_HV;
                if (gridType && model.secondCount > 1 && model.clearSpacingSecondCm > 0.0
                        && model.clearSpacingSecondCm < 1.0) {
                    model.secondCount--;
                    tvSecondCount.setText(String.valueOf(model.secondCount));
                    recalculateAll();
                    Toast.makeText(this, "Ya no caben más barrotes en Sentido 2: la luz libre mínima es 1 cm",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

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

        double rawW = parseDouble(etWidthCm, 100.0);
        double rawH = parseDouble(etHeightCm, 100.0);
        model.widthCm = LocalizationHelper.toCmFromInput(rawW, model.unitSystem);
        model.heightCm = LocalizationHelper.toCmFromInput(rawH, model.unitSystem);

        model.isOuterMeasure = cbOuterMeasure.isChecked();
        model.frameMitreCut = cbMitreCut.isChecked();
        model.frameEdgeOn = cbFrameEdgeOn.isChecked();
        model.enableSecondDirection = cbSecondDirection.isChecked();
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
