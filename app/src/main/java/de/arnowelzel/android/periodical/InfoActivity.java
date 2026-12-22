/*
 * Periodical "info" activity with trend charts, BBT curve, and medical summary PDF export
 * Copyright (C) 2012-2025 Arno Welzel
 * Copyright (C) 2026 Haoke Community Optimization
 *
 * This code is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package de.arnowelzel.android.periodical;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.widget.Toolbar;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class InfoActivity extends BaseLocaleActivity {

    private PeriodicalDatabase dbMain;
    private ActivityResultLauncher<Intent> pickDateResultLauncher;
    private ActivityResultLauncher<Intent> exportPdfResultLauncher;
    private final ExecutorService exportExecutor = Executors.newSingleThreadExecutor();

    @SuppressLint("DefaultLocale")
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final Context appContext = getApplicationContext();
        assert appContext != null;

        setContentView(R.layout.info);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        assert actionBar != null;
        actionBar.setDisplayHomeAsUpEnabled(true);
        actionBar.setTitle(R.string.info_title);

        applySystemBarInsets(findViewById(R.id.root_info), toolbar, findViewById(R.id.infoview));

        dbMain = new PeriodicalDatabase(appContext);
        dbMain.loadCalculatedData();

        TextView pausedBadge = findViewById(R.id.infoPausedBadge);
        pausedBadge.setVisibility(dbMain.predictionPaused ? View.VISIBLE : View.GONE);

        TextView viewCountEntries = findViewById(R.id.infoCountEntries);
        TextView viewAverage = findViewById(R.id.infoDurationAverage);
        TextView viewMedian = findViewById(R.id.infoDurationMedian);
        TextView viewShortest = findViewById(R.id.infoDurationShortest);
        TextView viewLongest = findViewById(R.id.infoDurationLongest);
        TextView viewAvgPeriodDur = findViewById(R.id.infoAveragePeriodDuration);
        TextView viewInsufficient = findViewById(R.id.infoInsufficientNotice);

        String na = getString(R.string.label_not_available);
        viewCountEntries.setText(String.format(Locale.ENGLISH, "%d", dbMain.cycleCount));
        viewAvgPeriodDur.setText(dbMain.averagePeriodDuration > 0
                ? getString(R.string.label_days_value, dbMain.averagePeriodDuration)
                : na);

        if (dbMain.hasCycleStats) {
            viewAverage.setText(getString(R.string.label_days_value, dbMain.cycleAverage));
            viewMedian.setText(getString(R.string.label_days_value, dbMain.cycleMedian));
            viewShortest.setText(getString(R.string.label_days_value, dbMain.cycleShortest));
            viewLongest.setText(getString(R.string.label_days_value, dbMain.cycleLongest));
            viewInsufficient.setVisibility(View.GONE);
        } else {
            viewAverage.setText(na);
            viewMedian.setText(na);
            viewShortest.setText(na);
            viewLongest.setText(na);
            viewInsufficient.setVisibility(View.VISIBLE);
        }

        // Cycle trend bar chart
        CycleTrendChartView cycleChart = findViewById(R.id.chartCycleTrend);
        TextView cycleEmpty = findViewById(R.id.infoChartCycleEmpty);
        TextView cycleLegend = findViewById(R.id.infoChartCycleLegend);
        if (dbMain.hasCycleStats) {
            cycleChart.setVisibility(View.VISIBLE);
            cycleEmpty.setVisibility(View.GONE);
            cycleLegend.setVisibility(View.VISIBLE);
            cycleLegend.setText(getString(R.string.info_chart_cycle_avg_legend, dbMain.cycleAverage));
            cycleChart.setCycleData(dbMain.cycleRecords, dbMain.cycleAverage);
        } else {
            cycleChart.setVisibility(View.GONE);
            cycleLegend.setVisibility(View.GONE);
            cycleEmpty.setVisibility(View.VISIBLE);
        }

        // Basal body temperature line chart
        BbtChartView bbtChart = findViewById(R.id.chartBbtCurve);
        TextView bbtEmpty = findViewById(R.id.infoChartBbtEmpty);
        if (!dbMain.recentBbtPoints.isEmpty()) {
            bbtChart.setVisibility(View.VISIBLE);
            bbtEmpty.setVisibility(View.GONE);
            bbtChart.setBbtPoints(dbMain.recentBbtPoints);
        } else {
            bbtChart.setVisibility(View.GONE);
            bbtEmpty.setVisibility(View.VISIBLE);
        }

        pickDateResultLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        handleActivityResultPickDate(result.getData());
                    }
                });

        exportPdfResultLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri targetUri = result.getData().getData();
                        if (targetUri != null) {
                            runPdfExportAsync(targetUri);
                        }
                    }
                });
    }

    @Override
    protected void onDestroy() {
        exportExecutor.shutdown();
        if (dbMain != null) {
            dbMain.close();
            dbMain = null;
        }
        super.onDestroy();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    public void showList(View v) {
        pickDateResultLauncher.launch(new Intent(InfoActivity.this, ListActivity.class));
    }

    public void showListDetails(View v) {
        pickDateResultLauncher.launch(new Intent(InfoActivity.this, ListDetailsActivity.class));
    }

    public void copyMedicalSummary(View v) {
        if (dbMain == null) return;
        String summary = MedicalSummaryGenerator.buildPlainTextSummary(this, dbMain);
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(getString(R.string.medical_summary_title), summary));
            Toast.makeText(this, R.string.medical_summary_copied, Toast.LENGTH_SHORT).show();
        }
    }

    public void exportMedicalPdf(View v) {
        String stamp = new SimpleDateFormat("yyyyMMdd", Locale.ENGLISH).format(new Date());
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        intent.putExtra(Intent.EXTRA_TITLE, "Periodical-summary-" + stamp + ".pdf");
        try {
            PrivacyLockManager.suppressNextLockOnce();
            exportPdfResultLauncher.launch(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.storage_picker_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    private void runPdfExportAsync(Uri targetUri) {
        final Context localized = AppLocaleManager.wrapContext(getApplicationContext());
        exportExecutor.execute(() -> {
            boolean ok = false;
            if (dbMain != null) {
                ok = MedicalSummaryGenerator.exportPdfToUri(localized, dbMain, targetUri);
            }
            final boolean resultOk = ok;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(this,
                        resultOk ? R.string.medical_pdf_exported : R.string.medical_pdf_failed,
                        Toast.LENGTH_SHORT).show();
            });
        });
    }

    protected void handleActivityResultPickDate(Intent data) {
        Bundle extras = data.getExtras();
        if (extras != null) {
            Intent intent = getIntent();
            intent.putExtras(extras);
            setResult(RESULT_OK, intent);
        }
        finish();
    }
}
