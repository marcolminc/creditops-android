package com.marcolminc.creditopsv2.ui.connectionlost;

import android.animation.Keyframe;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.provider.Settings;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.marcolminc.creditopsv2.R;

public class RobotPlugView extends View {

    private static final float DESIGN_WIDTH = 240f;
    private static final float DESIGN_HEIGHT = 170f;

    // Paints
    private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint secondaryStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint errorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint warningSparkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tertiaryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint socketHolePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mutedLegsPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    // Animation values
    private float plugThrustPx = 0f;
    private float socketShakePx = 0f;
    private float sparkAlpha = 0f;
    private float sparkScale = 0.3f;
    private float sparkRotationDeg = 0f;
    private float legLiftLeft = 0f;
    private float legRotateLeft = 0f;
    private float legLiftRight = 0f;
    private float legRotateRight = 0f;
    private float armRotateDeg = 0f;
    private float wobbleDeg = 0f;
    private float floatYPx = 0f;
    private float sparkFlickerAlpha = 1f;

    private ValueAnimator masterAnimator;
    private ValueAnimator armAnimator;
    private ValueAnimator wobbleAnimator;
    private ValueAnimator floatAnimator;
    private ValueAnimator flickerAnimator;

    private final Path socketPlatePath = new Path();
    private final Path armPath = new Path();
    private final Path wirePath = new Path();
    private final Path mouthPath = new Path();
    private final Path sweatPath = new Path();
    private final Path antSparkPath = new Path();
    private final Path starPath = new Path();
    private final RectF tempRect = new RectF();

    public RobotPlugView(Context context) {
        this(context, null);
    }

    public RobotPlugView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        outlinePaint.setStyle(Paint.Style.STROKE);
        outlinePaint.setStrokeWidth(2f);
        outlinePaint.setStrokeCap(Paint.Cap.ROUND);

        secondaryStrokePaint.setStyle(Paint.Style.STROKE);
        secondaryStrokePaint.setStrokeWidth(1.5f);
        secondaryStrokePaint.setStrokeCap(Paint.Cap.ROUND);

        bodyPaint.setStyle(Paint.Style.FILL);
        errorPaint.setStyle(Paint.Style.FILL);
        warningSparkPaint.setStyle(Paint.Style.FILL);
        tertiaryPaint.setStyle(Paint.Style.FILL);
        socketHolePaint.setStyle(Paint.Style.FILL);
        mutedLegsPaint.setStyle(Paint.Style.FILL);

        setupAnimators();
    }

    private int getColor(int attr) {
        TypedValue typedValue = new TypedValue();
        getContext().getTheme().resolveAttribute(attr, typedValue, true);
        return typedValue.data;
    }

    private void updateColors() {
        bodyPaint.setColor(getColor(com.google.android.material.R.attr.colorSurfaceContainerHigh));
        outlinePaint.setColor(getColor(com.google.android.material.R.attr.colorOnSurface));
        secondaryStrokePaint.setColor(getColor(com.google.android.material.R.attr.colorOutline));
        errorPaint.setColor(getColor(androidx.appcompat.R.attr.colorError));
        warningSparkPaint.setColor(getColor(R.attr.colorWarningSpark));
        tertiaryPaint.setColor(getColor(com.google.android.material.R.attr.colorTertiary));
        socketHolePaint.setColor(0xFF2A2A33); // Fixed dark color
        mutedLegsPaint.setColor(getColor(com.google.android.material.R.attr.colorOnSurfaceVariant));
    }

    private void setupAnimators() {
        // Master Animator - 3600ms
        Keyframe[] thrustKfs = {
            Keyframe.ofFloat(0f, 0f),
            Keyframe.ofFloat(0.10f, 0f),
            Keyframe.ofFloat(0.24f, 30f),
            Keyframe.ofFloat(0.29f, 24f),
            Keyframe.ofFloat(0.34f, 26f),
            Keyframe.ofFloat(0.58f, 26f),
            Keyframe.ofFloat(0.66f, -6f),
            Keyframe.ofFloat(0.72f, 2f),
            Keyframe.ofFloat(0.78f, 0f),
            Keyframe.ofFloat(1f, 0f)
        };
        PropertyValuesHolder thrustPvh = PropertyValuesHolder.ofKeyframe("thrust", thrustKfs);

        Keyframe[] shakeKfs = {
            Keyframe.ofFloat(0f, 0f),
            Keyframe.ofFloat(0.63f, 0f),
            Keyframe.ofFloat(0.67f, 3f),
            Keyframe.ofFloat(0.71f, -3f),
            Keyframe.ofFloat(0.75f, 0f),
            Keyframe.ofFloat(1f, 0f)
        };
        PropertyValuesHolder shakePvh = PropertyValuesHolder.ofKeyframe("shake", shakeKfs);

        Keyframe[] sparkAlphaKfs = {
            Keyframe.ofFloat(0f, 0f),
            Keyframe.ofFloat(0.21f, 0f),
            Keyframe.ofFloat(0.25f, 1f),
            Keyframe.ofFloat(0.31f, 0f),
            Keyframe.ofFloat(0.63f, 0f),
            Keyframe.ofFloat(0.67f, 1f),
            Keyframe.ofFloat(0.74f, 0f),
            Keyframe.ofFloat(1f, 0f)
        };
        PropertyValuesHolder sparkAlphaPvh = PropertyValuesHolder.ofKeyframe("sparkAlpha", sparkAlphaKfs);

        Keyframe[] sparkScaleKfs = {
            Keyframe.ofFloat(0f, 0.3f),
            Keyframe.ofFloat(0.21f, 0.3f),
            Keyframe.ofFloat(0.25f, 1.3f),
            Keyframe.ofFloat(0.31f, 0.5f),
            Keyframe.ofFloat(0.63f, 0.5f),
            Keyframe.ofFloat(0.67f, 1.7f),
            Keyframe.ofFloat(0.74f, 0.4f),
            Keyframe.ofFloat(1f, 0.4f)
        };
        PropertyValuesHolder sparkScalePvh = PropertyValuesHolder.ofKeyframe("sparkScale", sparkScaleKfs);

        Keyframe[] sparkRotKfs = {
            Keyframe.ofFloat(0f, 0f),
            Keyframe.ofFloat(0.21f, 0f),
            Keyframe.ofFloat(0.25f, 15f),
            Keyframe.ofFloat(0.31f, 25f),
            Keyframe.ofFloat(0.63f, 25f),
            Keyframe.ofFloat(0.67f, -20f),
            Keyframe.ofFloat(0.74f, -35f),
            Keyframe.ofFloat(1f, -35f)
        };
        PropertyValuesHolder sparkRotPvh = PropertyValuesHolder.ofKeyframe("sparkRot", sparkRotKfs);

        masterAnimator = ValueAnimator.ofPropertyValuesHolder(thrustPvh, shakePvh, sparkAlphaPvh, sparkScalePvh, sparkRotPvh);
        masterAnimator.setDuration(3600);
        masterAnimator.setInterpolator(new LinearInterpolator());
        masterAnimator.setRepeatCount(ValueAnimator.INFINITE);
        masterAnimator.addUpdateListener(animation -> {
            plugThrustPx = (float) animation.getAnimatedValue("thrust");
            socketShakePx = (float) animation.getAnimatedValue("shake");
            sparkAlpha = (float) animation.getAnimatedValue("sparkAlpha");
            sparkScale = (float) animation.getAnimatedValue("sparkScale");
            sparkRotationDeg = (float) animation.getAnimatedValue("sparkRot");

            float fraction = animation.getAnimatedFraction();
            legLiftLeft = getLegValue(fraction, true);
            legRotateLeft = getLegValue(fraction, false);
            legLiftRight = getLegValue((fraction + 0.5f) % 1.0f, true);
            legRotateRight = getLegValue((fraction + 0.5f) % 1.0f, false);

            invalidate();
        });

        // Independent Animators
        armAnimator = ValueAnimator.ofFloat(-4f, 5f);
        armAnimator.setDuration(1800);
        armAnimator.setRepeatMode(ValueAnimator.REVERSE);
        armAnimator.setRepeatCount(ValueAnimator.INFINITE);
        armAnimator.addUpdateListener(animation -> armRotateDeg = (float) animation.getAnimatedValue());

        wobbleAnimator = ValueAnimator.ofFloat(-2f, 2f);
        wobbleAnimator.setDuration(2600);
        wobbleAnimator.setRepeatMode(ValueAnimator.REVERSE);
        wobbleAnimator.setRepeatCount(ValueAnimator.INFINITE);
        wobbleAnimator.addUpdateListener(animation -> wobbleDeg = (float) animation.getAnimatedValue());

        floatAnimator = ValueAnimator.ofFloat(0f, -3f);
        floatAnimator.setDuration(2800);
        floatAnimator.setRepeatMode(ValueAnimator.REVERSE);
        floatAnimator.setRepeatCount(ValueAnimator.INFINITE);
        floatAnimator.addUpdateListener(animation -> floatYPx = (float) animation.getAnimatedValue());

        flickerAnimator = ValueAnimator.ofFloat(0f, 1f);
        flickerAnimator.setDuration(1000);
        flickerAnimator.setRepeatCount(ValueAnimator.INFINITE);
        flickerAnimator.addUpdateListener(animation -> {
            float f = animation.getAnimatedFraction();
            if (f < 0.45f) sparkFlickerAlpha = 1f;
            else if (f < 0.55f) sparkFlickerAlpha = 0.15f;
            else sparkFlickerAlpha = 1f;
        });
    }

    private float getLegValue(float fraction, boolean lift) {
        if (fraction <= 0.2f) {
            float t = fraction / 0.2f;
            return -3f * t;
        } else if (fraction <= 0.4f) {
            float t = (fraction - 0.2f) / 0.2f;
            return -3f * (1 - t);
        }
        return 0f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        updateColors();

        float scale = Math.min(getWidth() / DESIGN_WIDTH, getHeight() / DESIGN_HEIGHT);
        canvas.save();
        canvas.translate((getWidth() - DESIGN_WIDTH * scale) / 2f, (getHeight() - DESIGN_HEIGHT * scale) / 2f);
        canvas.scale(scale, scale);

        // Whole scene wobble and float
        canvas.rotate(wobbleDeg, DESIGN_WIDTH * 0.4f, DESIGN_HEIGHT * 0.55f);
        canvas.translate(0, floatYPx);

        // 1. Legs
        drawLeg(canvas, 54, 106, 63, 140, legLiftLeft, legRotateLeft);
        drawLeg(canvas, 88, 106, 97, 140, legLiftRight, legRotateRight);

        // 3. Left arm + hand
        canvas.save();
        canvas.rotate(armRotateDeg, 48, 63);
        outlinePaint.setStrokeWidth(7f);
        armPath.reset();
        armPath.moveTo(48, 60);
        armPath.cubicTo(34, 58, 26, 46, 24, 36);
        canvas.drawPath(armPath, outlinePaint);
        bodyPaint.setColor(getColor(com.google.android.material.R.attr.colorSurfaceContainerHigh));
        canvas.drawCircle(23, 34, 7, bodyPaint);
        canvas.drawCircle(23, 34, 7, outlinePaint);
        canvas.restore();

        // 4. Right shoulder stub
        outlinePaint.setStrokeWidth(2f);
        tempRect.set(110, 68, 124, 80);
        canvas.drawRoundRect(tempRect, 5, 5, bodyPaint);
        canvas.drawRoundRect(tempRect, 5, 5, outlinePaint);

        // 5. Cable from the robot shoulder to a separate plug connector.
        // The robot carries the cable; the connector itself approaches the socket.
        float cableTailX = 158 + plugThrustPx;
        float reach = cableTailX - 124f;
        float sag = Math.max(6f, Math.min(18f, 18f - reach * 0.32f));
        wirePath.reset();
        wirePath.moveTo(124f, 74f);
        wirePath.quadTo((124f + cableTailX) / 2f, 74f + sag, cableTailX, 74f);
        outlinePaint.setStrokeWidth(5.5f);
        canvas.drawPath(wirePath, outlinePaint);

        // 6. Socket hole interiors
        canvas.drawRoundRect(205, 65, 216, 74, 2, 2, socketHolePaint);
        canvas.drawRoundRect(205, 79, 216, 88, 2, 2, socketHolePaint);

        // 7. Plug prongs. They belong to the cable connector, not the robot hand.
        canvas.save();
        canvas.translate(plugThrustPx, 0);
        canvas.drawRoundRect(184, 67, 193, 73, 1.5f, 1.5f, outlinePaint);
        canvas.drawRoundRect(184, 79, 193, 85, 1.5f, 1.5f, outlinePaint);
        canvas.restore();

        // 8. Torso/head + face
        tempRect.set(46, 40, 114, 108);
        bodyPaint.setColor(getColor(com.google.android.material.R.attr.colorSurfaceContainerHigh));
        canvas.drawRoundRect(tempRect, 20, 20, bodyPaint);
        canvas.drawRoundRect(tempRect, 20, 20, outlinePaint);

        // Infinity emblem (simplified)
        secondaryStrokePaint.setStrokeWidth(1.5f);
        canvas.drawCircle(74, 85, 4, secondaryStrokePaint);
        canvas.drawCircle(86, 85, 4, secondaryStrokePaint);

        // Eyes (X)
        canvas.drawLine(60, 54, 68, 62, outlinePaint);
        canvas.drawLine(68, 54, 60, 62, outlinePaint);
        canvas.drawLine(88, 54, 96, 62, outlinePaint);
        canvas.drawLine(96, 54, 88, 62, outlinePaint);

        // Mouth (zigzag)
        mouthPath.reset();
        mouthPath.moveTo(64, 74);
        mouthPath.lineTo(70, 70);
        mouthPath.lineTo(76, 76);
        mouthPath.lineTo(82, 70);
        mouthPath.lineTo(88, 76);
        mouthPath.lineTo(94, 72);
        canvas.drawPath(mouthPath, outlinePaint);

        // Sweat drop
        int prevAlpha = bodyPaint.getAlpha();
        bodyPaint.setAlpha((int) (255 * sparkFlickerAlpha));
        sweatPath.reset();
        sweatPath.moveTo(98, 42);
        sweatPath.cubicTo(98, 46, 94, 48, 94, 44);
        sweatPath.cubicTo(94, 41, 96, 40, 98, 42);
        sweatPath.close();
        bodyPaint.setColor(getColor(R.attr.colorWarningSpark));
        canvas.drawPath(sweatPath, bodyPaint);
        bodyPaint.setAlpha(prevAlpha);

        // Antenna
        canvas.drawLine(80, 40, 80, 20, outlinePaint);
        canvas.drawCircle(80, 16, 4, errorPaint);
        
        // Antenna spark
        warningSparkPaint.setAlpha((int) (255 * sparkFlickerAlpha));
        antSparkPath.reset();
        antSparkPath.moveTo(90, 8);
        antSparkPath.lineTo(80, 22);
        antSparkPath.lineTo(88, 22);
        antSparkPath.lineTo(76, 38);
        canvas.drawPath(antSparkPath, warningSparkPaint);
        warningSparkPaint.setAlpha(255);

        // 9. Socket face-plate with DIFFERENCE
        canvas.save();
        canvas.translate(socketShakePx, 0);
        socketPlatePath.reset();
        socketPlatePath.addRoundRect(198, 50, 230, 98, 6, 6, Path.Direction.CW);
        Path hole1 = new Path();
        hole1.addRoundRect(205, 65, 216, 74, 2, 2, Path.Direction.CW);
        Path hole2 = new Path();
        hole2.addRoundRect(205, 79, 216, 88, 2, 2, Path.Direction.CW);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            socketPlatePath.op(hole1, Path.Op.DIFFERENCE);
            socketPlatePath.op(hole2, Path.Op.DIFFERENCE);
        }
        bodyPaint.setColor(getColor(com.google.android.material.R.attr.colorSurfaceContainerHigh));
        canvas.drawPath(socketPlatePath, bodyPaint);
        canvas.drawPath(socketPlatePath, outlinePaint);
        canvas.restore();

        // 10. Hand holding the cable + separate plug head.
        // The hand stays behind the connector so it no longer looks like fingers
        // are being pushed directly into the wall socket.
        canvas.save();
        canvas.translate(plugThrustPx, 0);

        // Small robot gripper wrapped around the cable tail.
        bodyPaint.setColor(getColor(com.google.android.material.R.attr.colorSurfaceContainerHigh));
        canvas.drawCircle(149, 74, 8, bodyPaint);
        canvas.drawCircle(149, 74, 8, outlinePaint);
        outlinePaint.setStrokeWidth(3f);
        canvas.drawLine(154, 68, 161, 70, outlinePaint);
        canvas.drawLine(154, 80, 161, 78, outlinePaint);

        // Cable strain relief between the gripper and the connector body.
        outlinePaint.setStrokeWidth(5.5f);
        canvas.drawLine(156, 74, 166, 74, outlinePaint);

        // Plug connector body and front collar.
        tertiaryPaint.setColor(getColor(com.google.android.material.R.attr.colorTertiary));
        canvas.drawRoundRect(166, 63, 184, 85, 4, 4, tertiaryPaint);
        canvas.drawRoundRect(166, 63, 184, 85, 4, 4, outlinePaint);
        bodyPaint.setColor(getColor(com.google.android.material.R.attr.colorSurfaceContainerHigh));
        canvas.drawRoundRect(181, 66, 187, 82, 2, 2, bodyPaint);
        canvas.drawRoundRect(181, 66, 187, 82, 2, 2, outlinePaint);
        canvas.restore();

        // 11. Spark burst
        if (sparkAlpha > 0) {
            canvas.save();
            canvas.translate(212, 71);
            canvas.scale(sparkScale, sparkScale);
            canvas.rotate(sparkRotationDeg);
            warningSparkPaint.setAlpha((int) (255 * sparkAlpha));
            drawStar(canvas, 0, 0, 13, 6, 8, warningSparkPaint);
            warningSparkPaint.setAlpha(255);
            canvas.restore();
        }

        canvas.restore();
    }

    private void drawLeg(Canvas canvas, float x, float y, float cx, float cy, float lift, float rotate) {
        canvas.save();
        canvas.rotate(rotate, x + 9, y);
        canvas.translate(0, lift);
        tempRect.set(x, y, x + 18, y + 32);
        canvas.drawRoundRect(tempRect, 7, 7, mutedLegsPaint);
        canvas.drawRoundRect(tempRect, 7, 7, outlinePaint);
        canvas.drawOval(cx - 13, cy - 6, cx + 13, cy + 6, mutedLegsPaint);
        canvas.drawOval(cx - 13, cy - 6, cx + 13, cy + 6, outlinePaint);
        canvas.restore();
    }

    private void drawStar(Canvas canvas, float cx, float cy, float outerRadius, float innerRadius, int points, Paint paint) {
        starPath.reset();
        double angle = Math.PI / points;
        for (int i = 0; i < 2 * points; i++) {
            float r = (i % 2 == 0) ? outerRadius : innerRadius;
            float x = (float) (cx + r * Math.cos(i * angle - Math.PI / 2));
            float y = (float) (cy + r * Math.sin(i * angle - Math.PI / 2));
            if (i == 0) starPath.moveTo(x, y);
            else starPath.lineTo(x, y);
        }
        starPath.close();
        canvas.drawPath(starPath, paint);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startAnimations();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimations();
        super.onDetachedFromWindow();
    }

    private void startAnimations() {
        float durationScale = 1f;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            durationScale = Settings.Global.getFloat(getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        }

        if (durationScale > 0) {
            masterAnimator.start();
            armAnimator.start();
            wobbleAnimator.start();
            floatAnimator.start();
            flickerAnimator.start();
        } else {
            // Static frame at fraction 0.45
            masterAnimator.setCurrentFraction(0.45f);
            invalidate();
        }
    }

    private void stopAnimations() {
        masterAnimator.cancel();
        armAnimator.cancel();
        wobbleAnimator.cancel();
        floatAnimator.cancel();
        flickerAnimator.cancel();
    }
}
