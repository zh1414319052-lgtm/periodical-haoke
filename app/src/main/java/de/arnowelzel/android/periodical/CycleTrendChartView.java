/*
 * Native Canvas bar/trend chart for recent menstrual cycle lengths (Issue #68 / #35)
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
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight zero-dependency bar chart plotting up to 12 recent valid cycle lengths
 * with a dashed average reference line and value labels. Zero allocations in onDraw().
 */
public class CycleTrendChartView extends View {
    private final List<PeriodicalDatabase.CycleRecord> data = new ArrayList<>();
    private final List<String> dateLabels = new ArrayList<>();
    private int averageLength = 0;

    private final float density;
    private final Paint paintBarNormal;
    private final Paint paintBarOutlier;
    private final Paint paintAvgLine;
    private final Paint paintAxis;
    private final Paint paintValueText;
    private final Paint paintLabelText;
    private final RectF barRect = new RectF();

    public CycleTrendChartView(Context context) {
        this(context, null);
    }

    public CycleTrendChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;

        paintBarNormal = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintBarNormal.setStyle(Paint.Style.FILL);
        paintBarNormal.setColor(ContextCompat.getColor(context, R.color.colorPeriodConfirmed));

        paintBarOutlier = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintBarOutlier.setStyle(Paint.Style.FILL);
        paintBarOutlier.setColor(ContextCompat.getColor(context, R.color.colorFocus));

        paintAvgLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintAvgLine.setStyle(Paint.Style.STROKE);
        paintAvgLine.setStrokeWidth(1.5f * density);
        paintAvgLine.setColor(ContextCompat.getColor(context, R.color.colorFertilityPredicted));
        paintAvgLine.setPathEffect(new DashPathEffect(new float[]{6f * density, 4f * density}, 0));

        paintAxis = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintAxis.setStyle(Paint.Style.STROKE);
        paintAxis.setStrokeWidth(1f * density);
        paintAxis.setColor(ContextCompat.getColor(context, R.color.colorSurfaceBorder));

        paintValueText = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintValueText.setColor(ContextCompat.getColor(context, R.color.colorTextPrimary));
        paintValueText.setTextSize(11f * density);
        paintValueText.setTextAlign(Paint.Align.CENTER);

        paintLabelText = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintLabelText.setColor(ContextCompat.getColor(context, R.color.colorTextSecondary));
        paintLabelText.setTextSize(10f * density);
        paintLabelText.setTextAlign(Paint.Align.CENTER);
    }

    public void setCycleData(@NonNull List<PeriodicalDatabase.CycleRecord> allRecords, int average) {
        data.clear();
        dateLabels.clear();
        this.averageLength = average;

        List<PeriodicalDatabase.CycleRecord> valid = new ArrayList<>();
        for (PeriodicalDatabase.CycleRecord rec : allRecords) {
            if (!rec.excluded && rec.cycleLength > 0) {
                valid.add(rec);
            }
        }

        int start = Math.max(0, valid.size() - 12);
        for (int i = start; i < valid.size(); i++) {
            PeriodicalDatabase.CycleRecord rec = valid.get(i);
            data.add(rec);
            int m = rec.startDate.get(Calendar.MONTH) + 1;
            int d = rec.startDate.get(Calendar.DAY_OF_MONTH);
            dateLabels.add(String.format(Locale.ENGLISH, "%d/%d", m, d));
        }
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int count = data.size();
        if (count == 0) {
            return;
        }

        float w = getWidth();
        float h = getHeight();
        float padLeft = 8f * density;
        float padRight = 8f * density;
        float padTop = 22f * density;
        float padBottom = 22f * density;

        float chartW = w - padLeft - padRight;
        float chartH = h - padTop - padBottom;
        if (chartW <= 0 || chartH <= 0) return;

        int maxVal = Math.max(averageLength, 20);
        int minVal = Integer.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            int len = data.get(i).cycleLength;
            if (len > maxVal) maxVal = len;
            if (len < minVal) minVal = len;
        }
        int baseVal = Math.max(0, Math.min(minVal - 6, 15));
        float span = Math.max(10f, (maxVal + 4) - baseVal);

        float baselineY = padTop + chartH;
        canvas.drawLine(padLeft, baselineY, w - padRight, baselineY, paintAxis);

        float slotW = chartW / count;
        float barW = Math.min(26f * density, slotW * 0.58f);
        float radius = 4f * density;

        for (int i = 0; i < count; i++) {
            int len = data.get(i).cycleLength;
            float ratio = Math.max(0.08f, (len - baseVal) / span);
            float barH = ratio * chartH;
            float centerX = padLeft + slotW * (i + 0.5f);
            float left = centerX - barW / 2f;
            float top = baselineY - barH;
            float right = centerX + barW / 2f;

            barRect.set(left, top, right, baselineY);
            Paint barPaint = (averageLength > 0 && Math.abs(len - averageLength) >= 5)
                    ? paintBarOutlier
                    : paintBarNormal;
            canvas.drawRoundRect(barRect, radius, radius, barPaint);

            canvas.drawText(Integer.toString(len), centerX, top - 4f * density, paintValueText);
            canvas.drawText(dateLabels.get(i), centerX, baselineY + 14f * density, paintLabelText);
        }

        // Dashed average reference line
        if (averageLength > baseVal) {
            float avgRatio = (averageLength - baseVal) / span;
            float avgY = baselineY - avgRatio * chartH;
            if (avgY >= padTop && avgY <= baselineY) {
                canvas.drawLine(padLeft, avgY, w - padRight, avgY, paintAvgLine);
            }
        }
    }
}
