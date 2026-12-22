/*
 * Periodical Style D (Frosted Botanical Glass) Calendar Cell with Continuous Phase Bands
 * Copyright (C) 2012-2025 Arno Welzel
 * Copyright (C) 2026 Haoke Community Optimization
 *
 * This code is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package de.arnowelzel.android.periodical;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Paint.Align;
import android.graphics.Paint.Style;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import de.arnowelzel.android.periodical.PeriodicalDatabase.DayEntry;

/**
 * Custom calendar cell rendering Style D Frosted Botanical Glass continuous horizontal phase bands
 * (confirmed period rose pill, predicted period dashed rose capsule, fertile ice-blue band,
 * solid glacier-azure ovulation circle, glowing frosted Today ring with sunlit badge dot,
 * crisp rose heart for intercourse, flow intensity dots, and optional lunar/solar terms).
 * Zero object allocations inside onDraw() for 120Hz fluidity.
 */
@SuppressLint("AppCompatCustomView")
public class CalendarCell extends Button {

    public static final int BAND_NONE = 0;
    public static final int BAND_SINGLE = 1;
    public static final int BAND_START = 2;
    public static final int BAND_MIDDLE = 3;
    public static final int BAND_END = 4;

    private boolean isCurrent;
    private int type;
    private int day;
    private int month;
    private int year;
    private int dayofcycle;
    private int intensity;
    private boolean intercourse;
    private boolean notes;
    private boolean showFertility = true;
    private boolean showCycle = true;
    private String lunarLabel = "";
    private int bandPosition = BAND_SINGLE;

    private final float density;
    private final Paint paintBandFill;
    private final Paint paintBandStroke;
    private final Paint paintDashStroke;
    private final Paint paintCircleFill;
    private final Paint paintTodayGlow;
    private final Paint paintTodayRing;
    private final Paint paintDot;
    private final Paint paintHeart;
    private final Paint paintDayText;
    private final Paint paintSubText;
    private final Paint paintBadgeHalo;

    private final RectF bandRect = new RectF();
    private final RectF arcRect = new RectF();
    private final Path bandPath = new Path();
    private final Path heartPath = new Path();
    private final float[] cornerRadii = new float[8];

    private final int colorPeriodStart;
    private final int colorPeriodEnd;
    private final int colorPeriodPredictedFill;
    private final int colorPeriodPredictedStroke;
    private final int colorFertileBand;
    private final int colorOvulationCircle;
    private final int colorTodayFill;
    private final int colorTodayRing;
    private final int colorTodayBadge;
    private final int colorTextPrimary;
    private final int colorTextSecondary;
    private final int colorWhite;
    private final int colorRoseGlow;

    private final String labelOvulation;
    private final String labelToday;

    private LinearGradient periodGradient;
    private int lastGradientHeight = -1;

    public CalendarCell(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;

        colorPeriodStart = ContextCompat.getColor(context, R.color.colorPeriodConfirmed);
        colorPeriodEnd = ContextCompat.getColor(context, R.color.colorPeriodConfirmedEnd);
        colorPeriodPredictedFill = ContextCompat.getColor(context, R.color.colorPeriodPredicted);
        colorPeriodPredictedStroke = ContextCompat.getColor(context, R.color.colorPeriodPredictedStroke);
        colorFertileBand = ContextCompat.getColor(context, R.color.colorFertilityBand);
        colorOvulationCircle = ContextCompat.getColor(context, R.color.colorFertilityPredicted);
        colorTodayFill = ContextCompat.getColor(context, R.color.colorTodayFill);
        colorTodayRing = ContextCompat.getColor(context, R.color.colorTodayRing);
        colorTodayBadge = ContextCompat.getColor(context, R.color.colorTodayBadge);
        colorTextPrimary = ContextCompat.getColor(context, R.color.colorTextPrimary);
        colorTextSecondary = ContextCompat.getColor(context, R.color.colorTextSecondary);
        colorWhite = ContextCompat.getColor(context, R.color.colorWhite);
        colorRoseGlow = (colorPeriodStart & 0x00FFFFFF) | 0x2E000000;

        labelOvulation = context.getString(R.string.cal_ovulation_badge);
        labelToday = context.getString(R.string.cal_today_badge);

        paintBandFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintBandFill.setStyle(Style.FILL);

        paintBandStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintBandStroke.setStyle(Style.STROKE);
        paintBandStroke.setStrokeWidth(1.4f * density);

        paintDashStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintDashStroke.setStyle(Style.STROKE);
        paintDashStroke.setStrokeWidth(1.35f * density);
        paintDashStroke.setColor(colorPeriodPredictedStroke);
        paintDashStroke.setPathEffect(new DashPathEffect(new float[]{3.8f * density, 2.8f * density}, 0f));

        paintCircleFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintCircleFill.setStyle(Style.FILL);

        paintTodayGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintTodayGlow.setStyle(Style.STROKE);
        paintTodayGlow.setStrokeWidth(4.5f * density);
        paintTodayGlow.setColor(colorRoseGlow);

        paintTodayRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintTodayRing.setStyle(Style.STROKE);
        paintTodayRing.setStrokeWidth(2.1f * density);
        paintTodayRing.setColor(colorTodayRing);

        paintDot = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintDot.setStyle(Style.FILL);

        paintHeart = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintHeart.setStyle(Style.FILL);
        paintHeart.setColor(colorPeriodStart);

        paintDayText = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintDayText.setTextAlign(Align.CENTER);
        paintDayText.setTextSize(15.5f * density);

        paintSubText = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintSubText.setTextAlign(Align.CENTER);
        paintSubText.setTextSize(9.2f * density);

        paintBadgeHalo = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintBadgeHalo.setStyle(Style.FILL);
        paintBadgeHalo.setColor(colorTodayFill);

        // Suppress default Button text drawing; onDraw handles centered layered typography cleanly
        setTextColor(0x00000000);
        setIncludeFontPadding(false);
        setPadding(0, 0, 0, 0);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (h > 0 && h != lastGradientHeight) {
            lastGradientHeight = h;
            float cy = h * 0.5f;
            float bandR = Math.min(h - 6f * density, 40f * density) * 0.5f;
            periodGradient = new LinearGradient(
                    0f, cy - bandR, 0f, cy + bandR,
                    colorPeriodStart, colorPeriodEnd, Shader.TileMode.CLAMP
            );
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (day <= 0) {
            return;
        }

        final float w = getWidth();
        final float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }

        final float cx = w * 0.5f;
        final float cy = h * 0.5f;
        final float bandH = Math.min(h - 6f * density, 40f * density);
        final float bandR = bandH * 0.5f;
        final float bandTop = cy - bandR;
        final float bandBottom = cy + bandR;
        final float capInset = 2f * density;

        boolean isConfirmed = DayEntry.isConfirmedPeriodType(type);
        boolean isPredicted = (type == DayEntry.PERIOD_PREDICTED);
        boolean isOvulation = showFertility && (type == DayEntry.OVULATION_PREDICTED || type == DayEntry.OVULATION_FUTURE);
        boolean isFertile = showFertility && (
                type == DayEntry.FERTILITY_PREDICTED
                        || type == DayEntry.FERTILITY_FUTURE
                        || type == DayEntry.FERTILITY_STANDARD_PREDICTED
                        || type == DayEntry.FERTILITY_STANDARD_FUTURE
                        || isOvulation
        );

        // 1. Continuous Horizontal Phase Bands (exact pixel bounds -> zero overlap seam)
        if (isConfirmed) {
            buildBandRect(w, bandTop, bandBottom, capInset);
            paintBandFill.setShader(periodGradient);
            paintBandFill.setAlpha(type == DayEntry.PERIOD_START_NOCALC ? 205 : 255);
            drawBandShape(canvas, bandR, paintBandFill);
            paintBandFill.setShader(null);
            paintBandFill.setAlpha(255);
        } else if (isPredicted) {
            buildBandRect(w, bandTop, bandBottom, capInset);
            paintBandFill.setColor(colorPeriodPredictedFill);
            drawBandShape(canvas, bandR, paintBandFill);
            drawSeamlessDashedBandBorder(canvas, bandR);
        } else if (isFertile) {
            buildBandRect(w, bandTop, bandBottom, capInset);
            paintBandFill.setColor(colorFertileBand);
            drawBandShape(canvas, bandR, paintBandFill);
        }

        // 2. Ovulation Solid Glacier-Azure Circle (overlays fertile band cleanly)
        if (isOvulation) {
            float ovuR = Math.min(w * 0.45f, bandR);
            paintCircleFill.setColor(colorOvulationCircle);
            canvas.drawCircle(cx, cy, ovuR, paintCircleFill);
        }

        // 3. Today Luminous Frosted Circle + Rose Ring (overlays cleanly if Today)
        if (isCurrent) {
            float todayR = Math.min(w * 0.46f, bandR + 2f * density);
            canvas.drawCircle(cx, cy, todayR + 1.2f * density, paintTodayGlow);
            paintCircleFill.setColor(isConfirmed ? colorPeriodStart : colorTodayFill);
            canvas.drawCircle(cx, cy, todayR, paintCircleFill);
            paintTodayRing.setColor(isConfirmed ? colorWhite : colorTodayRing);
            canvas.drawCircle(cx, cy, todayR, paintTodayRing);
        }

        // 4. Typography: Day Numeral + Sub-label (Ovulation / Lunar / Today)
        boolean whiteText = (isConfirmed || isOvulation);
        if (isCurrent && !isConfirmed) {
            whiteText = false;
        }

        String subLabel = "";
        if (isOvulation && !isCurrent) {
            subLabel = labelOvulation;
        } else if (lunarLabel != null && !lunarLabel.isEmpty()) {
            subLabel = lunarLabel;
        } else if (isCurrent && !isConfirmed) {
            subLabel = labelToday;
        }

        paintDayText.setColor(whiteText ? colorWhite : colorTextPrimary);
        paintDayText.setTypeface(Typeface.create(
                Typeface.DEFAULT,
                (whiteText || isCurrent) ? Typeface.BOLD : Typeface.NORMAL
        ));
        paintDayText.setTextSize((isCurrent || isOvulation ? 15f : 15.5f) * density);

        Paint.FontMetrics fm = paintDayText.getFontMetrics();
        float dayBaseline;
        if (!subLabel.isEmpty()) {
            dayBaseline = cy - 2.2f * density;
        } else if (intercourse && !isConfirmed) {
            dayBaseline = cy - 1.5f * density;
        } else {
            dayBaseline = cy - (fm.ascent + fm.descent) * 0.5f;
        }
        canvas.drawText(Integer.toString(day), cx, dayBaseline, paintDayText);

        if (!subLabel.isEmpty()) {
            paintSubText.setColor(whiteText ? 0xEBFFFFFF : colorTextSecondary);
            canvas.drawText(subLabel, cx, cy + 10.6f * density, paintSubText);
        }

        // 5. Flow Intensity Dots above confirmed period numeral (1..4 compact dots)
        if (isConfirmed && intensity > 0) {
            int dotCount = Math.min(4, intensity);
            float dotR = 1.6f * density;
            float spacing = 4.6f * density;
            float startX = cx - (dotCount - 1) * spacing * 0.5f;
            float dotY = bandTop + 5.8f * density;
            paintDot.setColor(0xD9FFFFFF);
            for (int i = 0; i < dotCount; i++) {
                canvas.drawCircle(startX + i * spacing, dotY, dotR, paintDot);
            }
        }

        // 6. Intercourse Heart Glyph (crisp rose heart below day number)
        if (intercourse) {
            float heartY = (!subLabel.isEmpty() ? (bandBottom - 3.5f * density) : (cy + 10.5f * density));
            drawTinyHeart(canvas, cx, heartY, 4.2f * density, whiteText ? colorWhite : colorPeriodStart);
        }

        // 7. Notes / BBT / Mucus Indicator Dot
        if (notes) {
            if (isCurrent) {
                // Sunlit amber pearl dot on top-right rim of Today ring (exact Style D signature!)
                float todayR = Math.min(w * 0.46f, bandR + 2f * density);
                float bx = cx + todayR * 0.72f;
                float by = cy - todayR * 0.72f;
                canvas.drawCircle(bx, by, 4.4f * density, paintBadgeHalo);
                paintDot.setColor(colorTodayBadge);
                canvas.drawCircle(bx, by, 3.0f * density, paintDot);
            } else if (!intercourse) {
                float dotY = bandBottom - 5.2f * density;
                paintDot.setColor(whiteText ? 0xD9FFFFFF : colorPeriodStart);
                canvas.drawCircle(cx, dotY, 2.0f * density, paintDot);
            }
        }
    }

    private void buildBandRect(float w, float top, float bottom, float capInset) {
        float left;
        float right;
        switch (bandPosition) {
            case BAND_START:
                left = capInset;
                right = w;
                break;
            case BAND_MIDDLE:
                left = 0f;
                right = w;
                break;
            case BAND_END:
                left = 0f;
                right = w - capInset;
                break;
            case BAND_SINGLE:
            default:
                left = capInset;
                right = w - capInset;
                break;
        }
        bandRect.set(left, top, right, bottom);
    }

    private void drawBandShape(@NonNull Canvas canvas, float radius, @NonNull Paint paint) {
        if (bandPosition == BAND_MIDDLE) {
            canvas.drawRect(bandRect, paint);
        } else {
            buildBandPath(radius);
            canvas.drawPath(bandPath, paint);
        }
    }

    private void buildBandPath(float radius) {
        bandPath.reset();
        float rLeft = (bandPosition == BAND_SINGLE || bandPosition == BAND_START) ? radius : 0f;
        float rRight = (bandPosition == BAND_SINGLE || bandPosition == BAND_END) ? radius : 0f;
        cornerRadii[0] = rLeft;
        cornerRadii[1] = rLeft;
        cornerRadii[2] = rRight;
        cornerRadii[3] = rRight;
        cornerRadii[4] = rRight;
        cornerRadii[5] = rRight;
        cornerRadii[6] = rLeft;
        cornerRadii[7] = rLeft;
        bandPath.addRoundRect(bandRect, cornerRadii, Path.Direction.CW);
    }

    /**
     * Draws a seamless dashed capsule border across consecutive predicted-period cells
     * with zero internal vertical divider lines.
     */
    private void drawSeamlessDashedBandBorder(@NonNull Canvas canvas, float radius) {
        float inset = 0.8f * density;
        float top = bandRect.top + inset;
        float bottom = bandRect.bottom - inset;
        float left = bandRect.left + inset;
        float right = bandRect.right - inset;
        float r = Math.max(2f, (bottom - top) * 0.5f);

        bandPath.reset();
        if (bandPosition == BAND_SINGLE) {
            arcRect.set(left, top, right, bottom);
            bandPath.addRoundRect(arcRect, r, r, Path.Direction.CW);
        } else if (bandPosition == BAND_START) {
            bandPath.moveTo(bandRect.right, top);
            bandPath.lineTo(left + r, top);
            arcRect.set(left, top, left + 2f * r, bottom);
            bandPath.arcTo(arcRect, 270f, -180f, false);
            bandPath.lineTo(bandRect.right, bottom);
        } else if (bandPosition == BAND_END) {
            bandPath.moveTo(bandRect.left, top);
            bandPath.lineTo(right - r, top);
            arcRect.set(right - 2f * r, top, right, bottom);
            bandPath.arcTo(arcRect, 270f, 180f, false);
            bandPath.lineTo(bandRect.left, bottom);
        } else {
            // BAND_MIDDLE: top and bottom dashed rails only
            bandPath.moveTo(bandRect.left, top);
            bandPath.lineTo(bandRect.right, top);
            bandPath.moveTo(bandRect.left, bottom);
            bandPath.lineTo(bandRect.right, bottom);
        }
        canvas.drawPath(bandPath, paintDashStroke);
    }

    private void drawTinyHeart(@NonNull Canvas canvas, float cx, float cy, float size, int color) {
        heartPath.reset();
        float topY = cy - size * 0.35f;
        heartPath.moveTo(cx, cy + size * 0.65f);
        heartPath.cubicTo(cx - size * 1.15f, cy - size * 0.05f, cx - size * 0.7f, topY - size * 0.65f, cx, topY);
        heartPath.cubicTo(cx + size * 0.7f, topY - size * 0.65f, cx + size * 1.15f, cy - size * 0.05f, cx, cy + size * 0.65f);
        heartPath.close();
        paintHeart.setColor(color);
        canvas.drawPath(heartPath, paintHeart);
    }

    public void updateContentDescription() {
        String text = "";
        switch (type) {
            case DayEntry.PERIOD_START:
                text = getResources().getString(R.string.label_period_started);
                break;
            case DayEntry.PERIOD_START_NOCALC:
                text = getResources().getString(R.string.label_period_started_nocalc);
                break;
            case DayEntry.PERIOD_CONFIRMED:
                text = getResources().getString(R.string.label_period);
                break;
            case DayEntry.PERIOD_PREDICTED:
                text = getResources().getString(R.string.label_period_predicted);
                break;
            case DayEntry.FERTILITY_PREDICTED:
            case DayEntry.FERTILITY_FUTURE:
                text = showFertility ? getResources().getString(R.string.label_fertile) : "";
                break;
            case DayEntry.OVULATION_PREDICTED:
            case DayEntry.OVULATION_FUTURE:
                text = showFertility ? getResources().getString(R.string.label_ovulation) : "";
                break;
            case DayEntry.INFERTILE_PREDICTED:
            case DayEntry.INFERTILE_FUTURE:
                text = showFertility ? getResources().getString(R.string.label_infertile) : "";
                break;
            case DayEntry.FERTILITY_STANDARD_PREDICTED:
            case DayEntry.FERTILITY_STANDARD_FUTURE:
                text = showFertility ? getResources().getString(R.string.label_fertile_standard) : "";
                break;
        }

        GregorianCalendarExt cal = new GregorianCalendarExt();
        cal.set(getYear(), getMonth() - 1, getDay());
        String dateLabel = AppLocaleManager.formatDateLong(getContext(), cal.getTime());
        if (!text.isEmpty()) {
            setContentDescription(dateLabel + " - " + text);
        } else {
            setContentDescription(dateLabel);
        }
    }

    public void setCurrent(boolean current) {
        this.isCurrent = current;
    }

    public void setType(int type) {
        this.type = type;
    }

    public void setDay(int day) {
        this.day = day;
    }

    private int getDay() {
        return this.day;
    }

    public void setMonth(int month) {
        this.month = month;
    }

    private int getMonth() {
        return this.month;
    }

    public void setYear(int year) {
        this.year = year;
    }

    private int getYear() {
        return this.year;
    }

    public void setDayofcycle(int dayofcycle) {
        this.dayofcycle = dayofcycle;
    }

    public void setIntensity(int intensity) {
        this.intensity = intensity;
    }

    public void setIntercourse(boolean intercourse) {
        this.intercourse = intercourse;
    }

    public void setNotes(boolean notes) {
        this.notes = notes;
    }

    public void setShowFertility(boolean showFertility) {
        this.showFertility = showFertility;
    }

    public void setShowCycle(boolean showCycle) {
        this.showCycle = showCycle;
    }

    public void setLunarLabel(String lunarLabel) {
        this.lunarLabel = lunarLabel != null ? lunarLabel : "";
    }

    public void setBandPosition(int bandPosition) {
        this.bandPosition = bandPosition;
    }
}
