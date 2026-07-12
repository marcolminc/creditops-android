package com.marcolminc.creditopsv2.ui.connectionlost;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.AttributeSet;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

public class BlinkingStatusView extends AppCompatTextView {

    private String baseText;
    private ValueAnimator animator;
    private final float[] dotAlphas = new float[3];

    public BlinkingStatusView(Context context) {
        super(context);
        init();
    }

    public BlinkingStatusView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        baseText = getText().toString();
        setupAnimator();
    }

    private void setupAnimator() {
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(1200);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.addUpdateListener(animation -> {
            float fraction = animation.getAnimatedFraction();
            dotAlphas[0] = getDotAlpha(fraction);
            dotAlphas[1] = getDotAlpha((fraction + 0.2f) % 1.0f);
            dotAlphas[2] = getDotAlpha((fraction + 0.4f) % 1.0f);
            updateDots();
        });
    }

    private float getDotAlpha(float fraction) {
        // 0-20% -> 0.2, 50% -> 1.0, 100% -> 0.2
        if (fraction <= 0.2f) return 0.2f;
        if (fraction <= 0.5f) {
            float t = (fraction - 0.2f) / 0.3f;
            return 0.2f + 0.8f * t;
        }
        float t = (fraction - 0.5f) / 0.5f;
        return 1.0f - 0.8f * t;
    }

    private void updateDots() {
        String fullText = baseText + "...";
        SpannableString spannable = new SpannableString(fullText);
        int baseLen = baseText.length();

        for (int i = 0; i < 3; i++) {
            int alpha = (int) (dotAlphas[i] * 255);
            int color = (getCurrentTextColor() & 0x00FFFFFF) | (alpha << 24);
            spannable.setSpan(new ForegroundColorSpan(color), baseLen + i, baseLen + i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        setText(spannable);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (animator != null) animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        super.onDetachedFromWindow();
    }

    public void setBaseText(String text) {
        this.baseText = text;
        updateDots();
    }
}
