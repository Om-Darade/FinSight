package com.om.finsight.utils;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.om.finsight.R;

/**
 * Shared edge-to-edge inset handling, smooth animations, and Activity transitions.
 */
public final class UiEffects {

    private UiEffects() {
    }

    /**
     * Pads a root view cleanly around system status & navigation bars on Android 15/16/17+.
     */
    public static void applyEdgeToEdgePadding(View rootView) {
        if (rootView == null) {
            return;
        }
        final int baseLeft = rootView.getPaddingLeft();
        final int baseTop = rootView.getPaddingTop();
        final int baseRight = rootView.getPaddingRight();
        final int baseBottom = rootView.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(
                    baseLeft + bars.left,
                    baseTop + bars.top,
                    baseRight + bars.right,
                    baseBottom + bars.bottom
            );
            return windowInsets;
        });
    }

    public static void animateCurrency(TextView target, double toValue) {
        if (target == null) {
            return;
        }
        if (Math.abs(toValue) < 0.01) {
            target.setText(FormatUtils.formatCurrency(toValue));
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(0f, (float) toValue);
        animator.setDuration(550);
        animator.setInterpolator(new DecelerateInterpolator(1.6f));
        animator.addUpdateListener(anim -> {
            float val = (float) anim.getAnimatedValue();
            target.setText(FormatUtils.formatCurrency(val));
        });
        animator.start();
    }

    public static void animateProgress(ProgressBar progressBar, int toProgress) {
        if (progressBar == null) {
            return;
        }
        ObjectAnimator anim = ObjectAnimator.ofInt(progressBar, "progress", progressBar.getProgress(), toProgress);
        anim.setDuration(500);
        anim.setInterpolator(new DecelerateInterpolator(1.5f));
        anim.start();
    }

    public static void animateEntrance(View view, long delayMs) {
        if (view == null) {
            return;
        }
        view.setAlpha(0f);
        view.setTranslationY(24f);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delayMs)
                .setDuration(320)
                .setInterpolator(new DecelerateInterpolator(1.5f))
                .start();
    }

    public static void startWithSlide(Activity caller, Intent intent) {
        caller.startActivity(intent);
        caller.overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
    }

    public static void finishWithSlide(Activity activity) {
        activity.finish();
        activity.overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
    }
}
