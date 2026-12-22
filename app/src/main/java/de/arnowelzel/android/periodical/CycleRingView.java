/*
 * Style D Frosted Botanical Glass — Luminous Cycle Progress Ring Badge
 * Copyright (C) 2026 Haoke Community Optimization (based on Periodical by Arno Welzel)
 *
 * This code is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package de.arnowelzel.android.periodical;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

/**
 * Circular rose-to-azure progress ring showing the current cycle day inside the home frosted hero card.
 * Respects system reduced-motion setting and allocates zero objects inside onDraw().
 */
public class CycleRingView extends View {
    private final float density;
    private final Paint paintFill;
    private final Paint paintTrack;
    private final Paint paintProgress;
    private final Paint paintNumber;
    private final Paint paintUnit;
    private final RectF ringRect = new RectF();
    private final Matrix gradientMatrix = new Matrix();

    private String centerNumber = "—";
    private String centerUnit = "";
    private float targetFraction = 0f;
    private float animatedFraction = 0f;
    private ValueAnimator animator;

    public CycleRingView(Context context) {
        this(context, null);
    }

    public CycleRingView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;

        paintFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintFill.setStyle(Paint.Style.FILL);
        paintFill.setColor(ContextCompat.getColor(context, R.color.colorTodayFill));

        paintTrack = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintTrack.setStyle(Paint.Style.STROKE);
        paintTrack.setStrokeWidth(5.5f * density);
        paintTrack.setColor(ContextCompat.getColor(context, R.color.colorRingTrack));

        paintProgress = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintProgress.setStyle(Paint.Style.STROKE);
        paintProgress.setStrokeWidth(5.5f * density);
        paintProgress.setStrokeCap(Paint.Cap.ROUND);

        paintNumber = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintNumber.setColor(ContextCompat.getColor(context, R.color.colorTextPrimary));
        paintNumber.setTextAlign(Paint.Align.CENTER);
        paintNumber.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paintNumber.setTextSize(21f * density);

        paintUnit = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintUnit.setColor(ContextCompat.getColor(context, R.color.colorTextSecondary));
        paintUnit.setTextAlign(Paint.Align.CENTER);
        paintUnit.setTextSize(11f * density);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float stroke = paintProgress.getStrokeWidth();
        float pad = stroke / 2f + 2f * density;
        ringRect.set(pad, pad, w - pad, h - pad);

        int rose = ContextCompat.getColor(getContext(), R.color.colorPrimary);
        int roseLight = ContextCompat.getColor(getContext(), R.color.colorAccentLight);
        int azure = ContextCompat.getColor(getContext(), R.color.colorAccentAzure);
        SweepGradient sweep = new SweepGradient(
                w / 2f,
                h / 2f,
                new int[]{rose, roseLight, azure, rose},
                new float[]{0f, 0.35f, 0.72f, 1f}
        );
        gradientMatrix.reset();
        gradientMatrix.setRotate(-90f, w / 2f, h / 2f);
        sweep.setLocalMatrix(gradientMatrix);
        paintProgress.setShader(sweep);
    }

    public void setRingState(@NonNull String numberText, @NonNull String unitText, float progressFraction) {
        float clamped = Math.max(0f, Math.min(1f, progressFraction));
        this.centerNumber = numberText;
        this.centerUnit = unitText;
        boolean changed = Math.abs(clamped - this.targetFraction) > 0.01f;
        this.targetFraction = clamped;

        if (animator != null) {
            animator.cancel();
            animator = null;
        }

        if (changed && AnimationHelper.areAnimatorsEnabled() && clamped > 0f) {
            float start = animatedFraction > 0f ? animatedFraction : 0f;
            animator = ValueAnimator.ofFloat(start, clamped);
            animator.setDuration(420L);
            animator.setInterpolator(new DecelerateInterpolator(1.8f));
            animator.addUpdateListener(anim -> {
                animatedFraction = (float) anim.getAnimatedValue();
                invalidate();
            });
            animator.start();
        } else {
            animatedFraction = clamped;
            invalidate();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
            animatedFraction = targetFraction;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float radius = Math.min(ringRect.width(), ringRect.height()) / 2f;
        if (radius <= 0f) return;

        // Soft inner glass disk
        canvas.drawCircle(cx, cy, radius, paintFill);
        // Track ring
        canvas.drawArc(ringRect, 0f, 360f, false, paintTrack);
        // Gradient sweep progress
        if (animatedFraction > 0.01f) {
            canvas.drawArc(ringRect, -90f, 360f * animatedFraction, false, paintProgress);
        }

        // Centered typography
        if (centerUnit.isEmpty()) {
            Paint.FontMetrics fm = paintNumber.getFontMetrics();
            float textY = cy - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(centerNumber, cx, textY, paintNumber);
        } else {
            canvas.drawText(centerNumber, cx, cy + 2f * density, paintNumber);
            canvas.drawText(centerUnit, cx, cy + 16f * density, paintUnit);
        }
    }
}
