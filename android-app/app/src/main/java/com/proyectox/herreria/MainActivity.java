package com.proyectox.herreria;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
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
    private TextView tvResultsReport;

    private Spinner spShape, spFrameProfile, spInfillType, spInfillProfile;
    private EditText etWidthCm, etHeightCm, etFrameGauge, etFrameStockLen, etFrameStockPrice;
    private EditText etInfillPrice, etHubDiameter, etKerfMm, etMinScrapCm, etConsumables, etLaborCost;
    private CheckBox cbOuterMeasure, cbMitreCut, cbFrameEdgeOn;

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
        tvResultsReport = findViewById(R.id.tvResultsReport);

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

        cbOuterMeasure = findViewById(R.id.cbOuterMeasure);
        cbMitreCut = findViewById(R.id.cbMitreCut);
        cbFrameEdgeOn = findViewById(R.id.cbFrameEdgeOn);

        setupSpinners();
        setupButtons();
        recalculateAll();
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
                ProjectModel.InfillType.PIZZA_RADIAL.label,
                ProjectModel.InfillType.NONE.label
        };
        spInfillType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, infills));

        spFrameProfile.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, profileOptions));
        spInfillProfile.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, profileOptions));
        spInfillProfile.setSelection(4);

        AdapterView.OnItemSelectedListener recalcListener = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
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

    private void setupButtons() {
        findViewById(R.id.btnView2D).setOnClickListener(v -> workshop3DView.setPresetView(0f, 0f));
        findViewById(R.id.btnView3D).setOnClickListener(v -> workshop3DView.setPresetView(-24f, 32f));
        findViewById(R.id.btnViewEdge).setOnClickListener(v -> workshop3DView.setPresetView(-12f, 75f));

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

        cbOuterMeasure.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbMitreCut.setOnCheckedChangeListener((b, c) -> recalculateAll());
        cbFrameEdgeOn.setOnCheckedChangeListener((b, c) -> recalculateAll());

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
        else if (iIdx == 3) model.infillType = ProjectModel.InfillType.PIZZA_RADIAL;
        else model.infillType = ProjectModel.InfillType.NONE;

        ProfileOption fp = profileOptions[spFrameProfile.getSelectedItemPosition()];
        model.frameProfileName = fp.name;
        model.frameSideAIn = fp.sideAIn;
        model.frameSideBIn = fp.sideBIn;

        ProfileOption ip = profileOptions[spInfillProfile.getSelectedItemPosition()];
        model.infillProfileName = ip.name;
        model.infillSideAIn = ip.sideAIn;
        model.infillSideBIn = ip.sideBIn;

        model.widthCm = parseDouble(etWidthCm, 100.0);
        model.heightCm = parseDouble(etHeightCm, 100.0);
        model.isOuterMeasure = cbOuterMeasure.isChecked();
        model.frameMitreCut = cbMitreCut.isChecked();
        model.frameEdgeOn = cbFrameEdgeOn.isChecked();

        model.frameGauge = etFrameGauge.getText().toString().trim();
        model.frameStockLenM = Math.max(1.0, parseDouble(etFrameStockLen, 6.0));
        model.frameStockPrice = Math.max(0.0, parseDouble(etFrameStockPrice, 380.0));

        model.infillStockLenM = model.frameStockLenM;
        model.infillStockPrice = Math.max(0.0, parseDouble(etInfillPrice, 240.0));
        model.centerHubDiameterCm = Math.max(2.0, parseDouble(etHubDiameter, 12.0));
        model.kerfMm = Math.max(0.0, parseDouble(etKerfMm, 2.5));
        model.minUsableScrapCm = Math.max(0.0, parseDouble(etMinScrapCm, 25.0));
        model.consumablesCost = Math.max(0.0, parseDouble(etConsumables, 80.0));
        model.laborCost = Math.max(0.0, parseDouble(etLaborCost, 450.0));

        GeometryEngine.calculate(model);
        workshop3DView.setModel(model);

        tvLiveBanner.setText(model.cornerAngleSummary + "\n" + model.spacingAdvisory);

        StringBuilder sb = new StringBuilder();
        sb.append("=== LISTA DE CORTES ===\n");
        for (ProjectModel.CutPiece cp : model.cutList) {
            sb.append(String.format(Locale.US, "• %dx %s | %.2f cm | %s\n",
                    cp.quantity, cp.profileName, cp.lengthCm, cp.cutAngles));
        }

        sb.append("\n=== OPTIMIZACIÓN DE TRAMOS (").append(model.frameStockLenM).append(" m) ===\n");
        appendStockText(sb, model.frameStockResult);
        if (model.infillStockResult != null) {
            sb.append("\n");
            appendStockText(sb, model.infillStockResult);
        }

        sb.append("\n=== RESUMEN DE COSTOS ===\n");
        sb.append(String.format(Locale.US, "• Costo Tramos Completos: $%.2f MXN\n", model.totalPurchaseCost));
        sb.append(String.format(Locale.US, "• Consumibles + Mano Obra: $%.2f MXN\n", model.consumablesCost + model.laborCost));
        sb.append(String.format(Locale.US, "• TOTAL SUGERIDO CLIENTE: $%.2f MXN\n", model.totalProjectQuote));

        tvResultsReport.setText(sb.toString());
    }

    private void appendStockText(StringBuilder sb, ProjectModel.StockResult sr) {
        sb.append(sr.roleTitle).append(" - ").append(sr.profileDesc).append("\n");
        sb.append(String.format(Locale.US, "  Tramos a comprar: %d (Costo: $%.2f MXN)\n",
                sr.stockBarsNeeded, sr.purchaseCost));
        sb.append(String.format(Locale.US, "  Sobrante útil: %.1f cm | Merma no usable: %.1f cm\n",
                sr.usableScrapCm, sr.wasteScrapCm));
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
