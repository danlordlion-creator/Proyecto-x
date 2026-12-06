package com.proyectox.herreria;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import java.io.File;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private final ProjectModel model = new ProjectModel();
    private Workshop3DView workshop3DView;
    private TextView tvLiveBanner;
    private TextView tvBarCount;
    private TextView tvSecondCount;
    private TextView tvPocketLabel;
    private TextView tvGroupCount;
    private TextView tvTiltAngle;
    private TextView tvResultsReport;
    private Button btnToggleBrush, btnOri1, btnOri2;

    private Spinner spLanguage, spUnitSystem, spCurrency;
    private Spinner spShape, spFrameProfile, spInfillType, spInfillProfile;
    private EditText etWidthCm, etHeightCm, etFrameGauge, etFrameStockLen, etFrameStockPrice;
    private EditText etInfillPrice, etHubDiameter, etKerfMm, etMinScrapCm, etConsumables, etLaborCost, etPaintCost;
    private CheckBox cbOuterMeasure, cbMitreCut, cbFrameEdgeOn, cbSecondDirection, cbShowCenterHub;

    private boolean syncingInputs = false;

    private static class ProfileOption {
        final String name;
        final double sideAIn;
        final double sideBIn;

        ProfileOption(String name, double a, double b) {
            this.name = name;
            this.sideAIn = a;
            this.sideBIn = b;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    private final ProfileOption[] profileOptions = new ProfileOption[]{
            new ProfileOption("Tubular 2\" x 1\"", 2.0, 1.0),
            new ProfileOption("Tubular 2\" x 2\"", 2.0, 2.0),
            new ProfileOption("Tubular 1 1/2\" x 1 1/2\"", 1.5, 1.5),
            new ProfileOption("Tubular 1 1/2\" x 3/4\"", 1.5, 0.75),
            new ProfileOption("Tubular 1\" x 1\"", 1.0, 1.0),
            new ProfileOption("Tubular 3/4\" x 3/4\"", 0.75, 0.75),
            new ProfileOption("Tubular 1/2\" x 1/2\"", 0.5, 0.5),
            new ProfileOption("PTR 2\" x 2\"", 2.0, 2.0),
            new ProfileOption("PTR 3\" x 1 1/2\"", 3.0, 1.5),
            new ProfileOption("Solera 1\" x 1/4\"", 1.0, 0.25)
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        workshop3DView = findViewById(R.id.workshop3DView);
        tvLiveBanner = findViewById(R.id.tvLiveBanner);
        tvBarCount = findViewById(R.id.tvBarCount);
        tvSecondCount = findViewById(R.id.tvSecondCount);
        tvPocketLabel = findViewById(R.id.tvPocketLabel);
        tvGroupCount = findViewById(R.id.tvGroupCount);
        tvTiltAngle = findViewById(R.id.tvTiltAngle);
        tvResultsReport = findViewById(R.id.tvResultsReport);
        btnToggleBrush = findViewById(R.id.btnToggleBrush);
        btnOri1 = findViewById(R.id.btnOri1);
        btnOri2 = findViewById(R.id.btnOri2);

        spLanguage = findViewById(R.id.spLanguage);
        spUnitSystem = findViewById(R.id.spUnitSystem);
        spCurrency = findViewById(R.id.spCurrency);

        spShape = findViewById(R.id.spShape);
        spFrameProfile = findViewById(R.id.spFrameProfile);
        spInfillType = findViewById(R.id.spInfillType);
        spInfillProfile = findViewById(R.id.spInfillProfile);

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

    private ProjectModel.PocketOrientationGroup currentGroup() {
        if (model.pocketSections.isEmpty()) return null;
        int pIdx = Math.max(0, Math.min(model.selectedPocketIndex, model.pocketSections.size() - 1));
        int oIdx = Math.max(0, Math.min(model.selectedOrientationSlot, 1));
        return model.pocketSections.get(pIdx).orientations[oIdx];
    }

    private void syncPocketGroupControls() {
        if (model.pocketSections.isEmpty()) return;
        int pIdx = Math.max(0, Math.min(model.selectedPocketIndex, model.pocketSections.size() - 1));
        ProjectModel.PocketSection sec = model.pocketSections.get(pIdx);
        int oIdx = Math.max(0, Math.min(model.selectedOrientationSlot, 1));
        ProjectModel.PocketOrientationGroup grp = sec.orientations[oIdx];

        tvPocketLabel.setText(sec.label);
        tvGroupCount.setText(String.valueOf(Math.max(1, grp.count)));
        tvTiltAngle.setText(String.format(Locale.US, "%+.0f°", grp.tiltOffsetDeg));

        if (oIdx == 0) {
            btnOri1.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#38BDF8")));
            btnOri1.setTextColor(Color.parseColor("#0F172A"));
            btnOri2.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#475569")));
            btnOri2.setTextColor(Color.WHITE);
        } else {
            btnOri2.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#38BDF8")));
            btnOri2.setTextColor(Color.parseColor("#0F172A"));
            btnOri1.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#475569")));
            btnOri1.setTextColor(Color.WHITE);
        }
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
    }

    private void setupSpinners() {
        String[] shapes = new String[]{
                ProjectModel.ShapeType.RECTANGLE.label,
                ProjectModel.ShapeType.HEXAGON.label,
                ProjectModel.ShapeType.OCTAGON.label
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

        spFrameProfile.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, profileOptions));
        spInfillProfile.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, profileOptions));
        spInfillProfile.setSelection(4);

        AdapterView.OnItemSelectedListener recalcListener = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (syncingInputs) return;
                recalculateAll();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        };

        spShape.setOnItemSelectedListener(recalcListener);
        spFrameProfile.setOnItemSelectedListener(recalcListener);
        spInfillType.setOnItemSelectedListener(recalcListener);
        spInfillProfile.setOnItemSelectedListener(recalcListener);
    }

    private void enableBrush(boolean on) {
        workshop3DView.setBrushMode(on, this::recalculateAll);
        btnToggleBrush.setText(on ? "Pincel: ON" : "Pincel: OFF");
    }

    private void setupButtons() {
        findViewById(R.id.btnView2D).setOnClickListener(v -> {
            enableBrush(false);
            workshop3DView.setPresetView(0f, 0f);
        });
        findViewById(R.id.btnView3D).setOnClickListener(v -> {
            enableBrush(false);
            workshop3DView.setPresetView(-24f, 32f);
        });
        findViewById(R.id.btnViewEdge).setOnClickListener(v -> {
            enableBrush(false);
            workshop3DView.setPresetView(-12f, 75f);
        });

        btnToggleBrush.setOnClickListener(v -> enableBrush(!workshop3DView.isBrushMode()));

        findViewById(R.id.btnApplyBrush).setOnClickListener(v -> {
            enableBrush(false);
            recalculateAll();
            Toast.makeText(this, "Secciones aplicadas al espacio y orientación", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnClearBrush).setOnClickListener(v -> {
            model.customStrokes.clear();
            model.pocketSections.clear();
            model.selectedPocketIndex = 0;
            model.selectedOrientationSlot = 0;
            recalculateAll();
        });

        findViewById(R.id.btnPrevPocket).setOnClickListener(v -> {
            if (!model.pocketSections.isEmpty()) {
                model.selectedPocketIndex = (model.selectedPocketIndex - 1 + model.pocketSections.size()) % model.pocketSections.size();
                syncPocketGroupControls();
                recalculateAll();
            }
        });

        findViewById(R.id.btnNextPocket).setOnClickListener(v -> {
            if (!model.pocketSections.isEmpty()) {
                model.selectedPocketIndex = (model.selectedPocketIndex + 1) % model.pocketSections.size();
                syncPocketGroupControls();
                recalculateAll();
            }
        });

        btnOri1.setOnClickListener(v -> {
            model.selectedOrientationSlot = 0;
            syncPocketGroupControls();
            recalculateAll();
        });

        btnOri2.setOnClickListener(v -> {
            model.selectedOrientationSlot = 1;
            ProjectModel.PocketOrientationGroup g = currentGroup();
            if (g != null && !g.active) {
                g.active = true;
                g.baseAngleDeg = -45.0;
                if (g.count < 1) g.count = 1;
            }
            syncPocketGroupControls();
            recalculateAll();
        });

        findViewById(R.id.btnGroupMinus).setOnClickListener(v -> {
            ProjectModel.PocketOrientationGroup g = currentGroup();
            if (g != null && g.count > 1) {
                g.active = true;
                g.count--;
                syncPocketGroupControls();
                recalculateAll();
            }
        });

        findViewById(R.id.btnGroupPlus).setOnClickListener(v -> {
            ProjectModel.PocketOrientationGroup g = currentGroup();
            if (g != null && g.count < 25) {
                g.active = true;
                g.count++;
                syncPocketGroupControls();
                recalculateAll();
            }
        });

        findViewById(R.id.btnTiltMinus).setOnClickListener(v -> {
            ProjectModel.PocketOrientationGroup g = currentGroup();
            if (g != null) {
                g.active = true;
                g.tiltOffsetDeg = Math.max(-75.0, g.tiltOffsetDeg - 5.0);
                syncPocketGroupControls();
                recalculateAll();
            }
        });

        findViewById(R.id.btnTiltPlus).setOnClickListener(v -> {
            ProjectModel.PocketOrientationGroup g = currentGroup();
            if (g != null) {
                g.active = true;
                g.tiltOffsetDeg = Math.min(75.0, g.tiltOffsetDeg + 5.0);
                syncPocketGroupControls();
                recalculateAll();
            }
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
            }
        });

        cbOuterMeasure.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbMitreCut.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbFrameEdgeOn.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbSecondDirection.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbShowCenterHub.setOnCheckedChangeListener((b, c) -> recalculateAll());

        Button btnRecalc = findViewById(R.id.btnRecalculate);
        btnRecalc.setOnClickListener(v -> recalculateAll());

        findViewById(R.id.btnPdfWorkshop).setOnClickListener(v -> exportAndSharePdf(false));
        findViewById(R.id.btnPdfQuote).setOnClickListener(v -> exportAndSharePdf(true));
    }

    private void recalculateAll() {
        int sIdx = spShape.getSelectedItemPosition();
        if (sIdx == 0) model.shape = ProjectModel.ShapeType.RECTANGLE;
        else if (sIdx == 1) model.shape = ProjectModel.ShapeType.HEXAGON;
        else model.shape = ProjectModel.ShapeType.OCTAGON;

        int iIdx = spInfillType.getSelectedItemPosition();
        if (iIdx == 0) model.infillType = ProjectModel.InfillType.VERTICAL;
        else if (iIdx == 1) model.infillType = ProjectModel.InfillType.HORIZONTAL;
        else if (iIdx == 2) model.infillType = ProjectModel.InfillType.DIAGONAL;
        else if (iIdx == 3) model.infillType = ProjectModel.InfillType.CROSS_HV;
        else if (iIdx == 4) model.infillType = ProjectModel.InfillType.CROSS_X;
        else if (iIdx == 5) model.infillType = ProjectModel.InfillType.PIZZA_RADIAL;
        else if (iIdx == 6) model.infillType = ProjectModel.InfillType.CUSTOM_BRUSH;
        else model.infillType = ProjectModel.InfillType.NONE;

        ProfileOption fp = profileOptions[spFrameProfile.getSelectedItemPosition()];
        model.frameProfileName = fp.name;
        model.frameSideAIn = fp.sideAIn;
        model.frameSideBIn = fp.sideBIn;

        ProfileOption ip = profileOptions[spInfillProfile.getSelectedItemPosition()];
        model.infillProfileName = ip.name;
        model.infillSideAIn = ip.sideAIn;
        model.infillSideBIn = ip.sideBIn;

        double rawW = parseDouble(etWidthCm, 100.0);
        double rawH = parseDouble(etHeightCm, 100.0);
        model.widthCm = LocalizationHelper.toCmFromInput(rawW, model.unitSystem);
        model.heightCm = LocalizationHelper.toCmFromInput(rawH, model.unitSystem);

        model.isOuterMeasure = cbOuterMeasure.isChecked();
        model.frameMitreCut = cbMitreCut.isChecked();
        model.frameEdgeOn = cbFrameEdgeOn.isChecked();
        model.enableSecondDirection = cbSecondDirection.isChecked();
        model.showCenterHubCircle = cbShowCenterHub.isChecked();

        model.frameGauge = etFrameGauge.getText().toString().trim();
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
        syncPocketGroupControls();
        workshop3DView.setModel(model);

        tvLiveBanner.setText(model.cornerAngleSummary + "\n" + model.spacingAdvisory);

        StringBuilder sb = new StringBuilder();
        sb.append("=== LISTA DE CORTES ===\n");
        for (ProjectModel.CutPiece cp : model.cutList) {
            sb.append(String.format(Locale.US, "• %dx %s | %s\n  %s\n",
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

    private void exportAndSharePdf(boolean includePrices) {
        try {
            recalculateAll();
            File pdfFile = BlueprintPdfExporter.exportBlueprint(this, model, includePrices);
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", pdfFile);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("application/pdf");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Compartir o Imprimir Plano PDF"));
        } catch (Exception e) {
            Toast.makeText(this, "Error generando PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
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
