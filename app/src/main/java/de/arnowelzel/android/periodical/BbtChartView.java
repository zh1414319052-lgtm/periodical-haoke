/*
 * Native Canvas Basal Body Temperature (BBT) line curve view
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
import android.graphics.Paint;
import android.graphics.Path;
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
 * Lightweight Canvas line chart displaying up to 30 recent basal body temperature points (°C).
 * Zero object allocations inside onDraw().
 */
public class BbtChartView extends View {
    private final List<PeriodicalDatabase.BbtPoint> points = new ArrayList<>();
    private final List<String> dateLabels = new ArrayList<>();

    private final float density;
    private final Paint paintLine;
    private final Paint paintPoint;
    private final Paint paintGrid;
    private final Paint paintText;
    private final Paint paintAxisText;
    private final Path linePath = new Path();

    public BbtChartView(Context context) {
        this(context, null);
    }

    public BbtChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;

        paintLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintLine.setStyle(Paint.Style.STROKE);
        paintLine.setStrokeWidth(2.2f * density);
        paintLine.setColor(ContextCompat.getColor(context, R.color.colorFertilityPredicted));

        paintPoint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintPoint.setStyle(Paint.Style.FILL);
        paintPoint.setColor(ContextCompat.getColor(context, R.color.colorPeriodConfirmed));

        paintGrid = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintGrid.setStyle(Paint.Style.STROKE);
        paintGrid.setStrokeWidth(1f * density);
        paintGrid.setColor(ContextCompat.getColor(context, R.color.colorSurfaceBorder));

        paintText = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintText.setColor(ContextCompat.getColor(context, R.color.colorTextSecondary));
        paintText.setTextSize(10f * density);
        paintText.setTextAlign(Paint.Align.CENTER);

        paintAxisText = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintAxisText.setColor(ContextCompat.getColor(context, R.color.colorTextSecondary));
        paintAxisText.setTextSize(10f * density);
        paintAxisText.setTextAlign(Paint.Align.RIGHT);
    }

    public void setBbtPoints(@NonNull List<PeriodicalDatabase.BbtPoint> input) {
        points.clear();
        dateLabels.clear();
        points.addAll(input);
        for (PeriodicalDatabase.BbtPoint p : points) {
            int m = p.date.get(Calendar.MONTH) + 1;
            int d = p.date.get(Calendar.DAY_OF_MONTH);
            dateLabels.add(String.format(Locale.ENGLISH, "%d/%d", m, d));
        }
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int count = points.size();
        if (count == 0) {
            return;
        }

        float w = getWidth();
        float h = getHeight();
        float padLeft = 38f * density;
        float padRight = 14f * density;
        float padTop = 16f * density;
        float padBottom = 22f * density;

        float chartW = w - padLeft - padRight;
        float chartH = h - padTop - padBottom;
        if (chartW <= 0 || chartH <= 0) return;

        double minT = Double.MAX_VALUE;
        double maxT = Double.MIN_VALUE;
        for (int i = 0; i < count; i++) {
            double v = points.get(i).celsius;
            if (v < minT) minT = v;
            if (v > maxT) maxT = v;
        }
        double floorT = Math.floor((minT - 0.15) * 10.0) / 10.0;
        double ceilT = Math.ceil((maxT + 0.15) * 10.0) / 10.0;
        if (ceilT - floorT < 0.6) {
            floorT -= 0.2;
            ceilT += 0.2;
        }
        double spanT = ceilT - floorT;

        // Horizontal gridlines (3 levels: floor, mid, ceil)
        for (int g = 0; g <= 2; g++) {
            float frac = g / 2f;
            float y = padTop + chartH * (1f - frac);
            double val = floorT + spanT * frac;
            canvas.drawLine(padLeft, y, w - padRight, y, paintGrid);
            canvas.drawText(String.format(Locale.ENGLISH, "%.1f", val),
                    padLeft - 4f * density, y + 3.5f * density, paintAxisText);
        }

        // Build polyline path & draw data points
        linePath.reset();
        float stepX = count > 1 ? chartW / (count - 1) : 0f;
        int labelStride = Math.max(1, (int) Math.ceil(count / 6.0));
        float pointRadius = 3.5f * density;

        for (int i = 0; i < count; i++) {
            float x = count > 1 ? (padLeft + stepX * i) : (padLeft + chartW / 2f);
            float ratio = (float) ((points.get(i).celsius - floorT) / spanT);
            float y = padTop + chartH * (1f - ratio);
            if (i == 0) {
                linePath.moveTo(x, y);
            } else {
                linePath.lineTo(x, y);
            }
        }
        if (count > 1) {
            canvas.drawPath(linePath, paintLine);
        }

        for (int i = 0; i < count; i++) {
            float x = count > 1 ? (padLeft + stepX * i) : (padLeft + chartW / 2f);
            float ratio = (float) ((points.get(i).celsius - floorT) / spanT);
            float y = padTop + chartH * (1f - ratio);
            canvas.drawCircle(x, y, pointRadius, paintPoint);

            if (i == 0 || i == count - 1 || i % labelStride == 0) {
                canvas.drawText(dateLabels.get(i), x, padTop + chartH + 14f * density, paintText);
            }
        }
    }
}
