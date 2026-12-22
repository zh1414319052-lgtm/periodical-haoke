/*
 * Helper to create smooth GPU-composited calendar animations & tactile press motion
 * Copyright (C) 2012-2025 Arno Welzel
 * Copyright (C) 2026 Haoke Community Optimization
 *
 * This code is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package de.arnowelzel.android.periodical;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.AnimationSet;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.TranslateAnimation;

import androidx.annotation.NonNull;

/**
 * Helper for calm, reduced-motion-aware view transitions and tactile capsule scale feedback.
 */
class AnimationHelper {
    private static final long MONTH_DURATION_MS = 220L;

    static boolean areAnimatorsEnabled() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    private static Animation buildSlideFade(float fromX, float toX, float fromAlpha, float toAlpha) {
        AnimationSet set = new AnimationSet(true);
        if (!areAnimatorsEnabled()) {
            set.setDuration(0);
            return set;
        }
        TranslateAnimation translate = new TranslateAnimation(
                Animation.RELATIVE_TO_PARENT, fromX,
                Animation.RELATIVE_TO_PARENT, toX,
                Animation.RELATIVE_TO_PARENT, 0f,
                Animation.RELATIVE_TO_PARENT, 0f
        );
        AlphaAnimation alpha = new AlphaAnimation(fromAlpha, toAlpha);
        set.addAnimation(translate);
        set.addAnimation(alpha);
        set.setDuration(MONTH_DURATION_MS);
        set.setInterpolator(new DecelerateInterpolator(1.6f));
        return set;
    }

    static Animation inFromRightAnimation() {
        return buildSlideFade(+0.28f, 0f, 0.35f, 1f);
    }

    static Animation outToLeftAnimation() {
        return buildSlideFade(0f, -0.28f, 1f, 0.2f);
    }

    static Animation inFromLeftAnimation() {
        return buildSlideFade(-0.28f, 0f, 0.35f, 1f);
    }

    static Animation outToRightAnimation() {
        return buildSlideFade(0f, +0.28f, 1f, 0.2f);
    }

    /**
     * Attach calm tactile press scale (1.0 -> 0.97 -> 1.0) on primary/secondary frosted capsules.
     * Respects reduced-motion and restores immediately on ACTION_CANCEL / slide-out.
     */
    @SuppressLint("ClickableViewAccessibility")
    static void attachTactilePress(@NonNull View view) {
        view.setOnTouchListener((v, event) -> {
            if (!areAnimatorsEnabled()) {
                return false;
            }
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.animate().cancel();
                v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90L)
                        .setInterpolator(new DecelerateInterpolator()).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().cancel();
                v.animate().scaleX(1f).scaleY(1f).setDuration(130L)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
            return false;
        });
    }
}
