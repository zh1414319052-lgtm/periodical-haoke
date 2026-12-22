/*
 * Offline gynecological consultation summary text & PDF report generator
 * Copyright (C) 2026 Haoke Community Optimization (based on Periodical by Arno Welzel)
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

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Generates a structured offline medical consultation summary (plain text & A4 PDF)
 * covering LMP, cycle averages/median/range, average period duration, recent 12 periods,
 * frequent 6-month symptoms, and recent BBT range.
 */
public final class MedicalSummaryGenerator {
    private static final int A4_WIDTH_PT = 595;
    private static final int A4_HEIGHT_PT = 842;
    private static final int MARGIN_PT = 44;

    private MedicalSummaryGenerator() {
    }

    @NonNull
    public static String buildPlainTextSummary(@NonNull Context context, @NonNull PeriodicalDatabase db) {
        StringBuilder sb = new StringBuilder();
        String na = context.getString(R.string.label_not_available);

        sb.append(context.getString(R.string.medical_summary_title)).append("\n");
        sb.append(context.getString(R.string.medical_summary_generated,
                AppLocaleManager.formatDateMedium(context, new Date()))).append("\n\n");

        String lmpStr = db.latestPeriodStartDate != null
                ? AppLocaleManager.formatDateMedium(context, db.latestPeriodStartDate.getTime())
                : context.getString(R.string.medical_summary_none);
        sb.append(context.getString(R.string.medical_summary_lmp, lmpStr)).append("\n");

        String avgStr = db.hasCycleStats ? context.getString(R.string.label_days_value, db.cycleAverage) : na;
        String medStr = db.hasCycleStats ? context.getString(R.string.label_days_value, db.cycleMedian) : na;
        String minStr = db.hasCycleStats ? context.getString(R.string.label_days_value, db.cycleShortest) : na;
        String maxStr = db.hasCycleStats ? context.getString(R.string.label_days_value, db.cycleLongest) : na;
        String durStr = db.averagePeriodDuration > 0
                ? context.getString(R.string.label_days_value, db.averagePeriodDuration)
                : na;

        sb.append(context.getString(R.string.medical_summary_stats,
                db.cycleCount, avgStr, medStr, minStr, maxStr, durStr)).append("\n");

        if (db.predictionPaused) {
            sb.append("[").append(context.getString(R.string.status_banner_paused)).append("]\n");
        }
        sb.append("\n");

        // Recent periods (newest first, up to 12)
        sb.append(context.getString(R.string.medical_summary_recent_periods)).append("\n");
        if (db.cycleRecords.isEmpty()) {
            sb.append("  - ").append(context.getString(R.string.medical_summary_none)).append("\n");
        } else {
            int count = 0;
            for (int i = db.cycleRecords.size() - 1; i >= 0 && count < 12; i--, count++) {
                PeriodicalDatabase.CycleRecord rec = db.cycleRecords.get(i);
                String startStr = AppLocaleManager.formatDateMedium(context, rec.startDate.getTime());
                String durPart = context.getString(R.string.label_days_value, rec.periodDuration);
                String cyclePart = rec.cycleLength > 0
                        ? context.getString(R.string.label_days_value, rec.cycleLength)
                        : (rec.excluded ? context.getString(R.string.event_ignored) : na);
                sb.append("  • ").append(startStr)
                        .append("  |  ").append(context.getString(R.string.label_period)).append(": ").append(durPart)
                        .append("  |  ").append(context.getString(R.string.label_average_cycle)).append(": ").append(cyclePart)
                        .append("\n");
            }
        }
        sb.append("\n");

        // Frequent symptoms in the last 180 days
        sb.append(context.getString(R.string.medical_summary_top_symptoms)).append("\n");
        HashMap<Integer, Integer> freq = db.getRecentSymptomFrequencies(180);
        if (freq.isEmpty()) {
            sb.append("  - ").append(context.getString(R.string.medical_summary_none)).append("\n");
        } else {
            Map<Integer, String> idToName = buildSymptomNameMap(context, db);
            List<Map.Entry<Integer, Integer>> sorted = new ArrayList<>(freq.entrySet());
            Collections.sort(sorted, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
            int shown = 0;
            for (Map.Entry<Integer, Integer> item : sorted) {
                if (shown >= 8) break;
                String name = idToName.get(item.getKey());
                if (name == null) continue;
                sb.append("  • ").append(name).append(": ").append(item.getValue()).append("\n");
                shown++;
            }
        }
        sb.append("\n");

        // Recent BBT range
        if (!db.recentBbtPoints.isEmpty()) {
            double minT = Double.MAX_VALUE;
            double maxT = Double.MIN_VALUE;
            for (PeriodicalDatabase.BbtPoint pt : db.recentBbtPoints) {
                if (pt.celsius < minT) minT = pt.celsius;
                if (pt.celsius > maxT) maxT = pt.celsius;
            }
            sb.append(context.getString(R.string.medical_summary_bbt,
                    db.recentBbtPoints.size(), minT, maxT)).append("\n\n");
        }

        sb.append(context.getString(R.string.info_medical_notice));
        return sb.toString();
    }

    @NonNull
    private static Map<Integer, String> buildSymptomNameMap(
            @NonNull Context context,
            @NonNull PeriodicalDatabase db
    ) {
        Map<Integer, String> map = new HashMap<>();
        for (SymptomCatalog.Item item : SymptomCatalog.ITEMS) {
            map.put(item.id, context.getString(item.labelRes));
        }
        for (CustomSymptomManager.CustomTag tag : db.getCustomTags()) {
            map.put(tag.id, tag.name);
        }
        return map;
    }

    /**
     * Render the consultation summary into a crisp multi-page A4 PDF written to a SAF document URI.
     */
    public static boolean exportPdfToUri(
            @NonNull Context context,
            @NonNull PeriodicalDatabase db,
            @NonNull Uri targetUri
    ) {
        String text = buildPlainTextSummary(context, db);
        String[] lines = text.split("\n");

        PdfDocument pdf = new PdfDocument();
        TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(Color.parseColor("#B71C1C"));
        titlePaint.setTextSize(18f);
        titlePaint.setFakeBoldText(true);

        TextPaint bodyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setColor(Color.parseColor("#212121"));
        bodyPaint.setTextSize(11.5f);

        int usableWidth = A4_WIDTH_PT - MARGIN_PT * 2;
        int pageNum = 1;
        PdfDocument.Page page = pdf.startPage(
                new PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, pageNum).create());
        Canvas canvas = page.getCanvas();
        float y = MARGIN_PT;

        try {
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                TextPaint paint = (i == 0) ? titlePaint : bodyPaint;
                if (line.isEmpty()) {
                    y += 10f;
                    continue;
                }
                StaticLayout layout = StaticLayout.Builder
                        .obtain(line, 0, line.length(), paint, usableWidth)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(3f, 1.0f)
                        .setIncludePad(false)
                        .build();

                if (y + layout.getHeight() > A4_HEIGHT_PT - MARGIN_PT) {
                    pdf.finishPage(page);
                    pageNum++;
                    page = pdf.startPage(
                            new PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, pageNum).create());
                    canvas = page.getCanvas();
                    y = MARGIN_PT;
                }

                canvas.save();
                canvas.translate(MARGIN_PT, y);
                layout.draw(canvas);
                canvas.restore();
                y += layout.getHeight() + (i == 0 ? 10f : 4f);
            }
            pdf.finishPage(page);

            try (OutputStream out = context.getContentResolver().openOutputStream(targetUri, "wt")) {
                if (out == null) return false;
                pdf.writeTo(out);
                out.flush();
                return true;
            }
        } catch (IOException | RuntimeException e) {
            return false;
        } finally {
            pdf.close();
        }
    }
}
