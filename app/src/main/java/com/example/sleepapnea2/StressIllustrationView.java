package com.example.sleepapnea2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * A premium, ultra-fluid StressIllustrationView matching MindSync requirements.
 * Employs procedural loops with integrated notification icons and an enlarged character asset.
 */
public class StressIllustrationView extends View {

    // ── Paint Objects ──────────────────────────────────────────────────────────
    private final Paint paintSkin       = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintHair       = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintShirt      = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintPants      = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintAnxietyLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintFaceDetail = new Paint(Paint.ANTI_ALIAS_FLAG);

    // Notification Icon Paints
    private final Paint paintBubble     = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintEnvelope   = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintBell       = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintBolt       = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintText       = new Paint(Paint.ANTI_ALIAS_FLAG);

    // ── Animation Time State ───────────────────────────────────────────────────
    private float timeTicker = 0f;
    private ValueAnimator timeAnimator;

    // ── Smooth Interpolated Stress ─────────────────────────────────────────────
    private float currentStress = 0f;
    private float targetStress = 0f;
    private ValueAnimator stressTransitionAnimator;

    public StressIllustrationView(Context context) {
        super(context);
        init();
    }

    public StressIllustrationView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public StressIllustrationView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        // Flat UI palettes matching design specifications
        paintSkin.setColor(Color.parseColor("#FFD1BA"));
        paintHair.setColor(Color.parseColor("#1E1A3A"));
        paintShirt.setColor(Color.parseColor("#3D8EF0"));
        paintPants.setColor(Color.parseColor("#5A3E65"));

        // Smooth ribbon stroke rendering settings
        paintAnxietyLine.setStyle(Paint.Style.STROKE);
        paintAnxietyLine.setStrokeCap(Paint.Cap.ROUND);
        paintAnxietyLine.setStrokeJoin(Paint.Join.ROUND);

        paintFaceDetail.setColor(Color.parseColor("#1E1A3A"));
        paintFaceDetail.setStyle(Paint.Style.STROKE);
        paintFaceDetail.setStrokeCap(Paint.Cap.ROUND);

        // Notification Icon Colors from mockup
        paintBubble.setColor(Color.parseColor("#EF4444"));
        paintEnvelope.setColor(Color.parseColor("#3B82F6"));
        paintBell.setColor(Color.parseColor("#FBBF24"));
        paintBolt.setColor(Color.parseColor("#F59E0B"));

        paintText.setColor(Color.WHITE);
        paintText.setTextAlign(Paint.Align.CENTER);
        paintText.setFakeBoldText(true);

        // Infinite linear timer driving fluid mechanical math waves
        timeAnimator = ValueAnimator.ofFloat(0f, 100f);
        timeAnimator.setDuration(40000);
        timeAnimator.setRepeatCount(ValueAnimator.INFINITE);
        timeAnimator.setRepeatMode(ValueAnimator.RESTART);
        timeAnimator.setInterpolator(new LinearInterpolator());
        timeAnimator.addUpdateListener(animation -> {
            Object val = animation.getAnimatedValue();
            if (val instanceof Float) {
                timeTicker = (Float) val;
                invalidate();
            }
        });
        timeAnimator.start();
    }

    public void setStressLevel(float level) {
        final float clampedTarget = Math.max(0f, Math.min(10f, level));
        this.targetStress = clampedTarget;

        post(new Runnable() {
            @Override
            public void run() {
                if (stressTransitionAnimator != null) {
                    stressTransitionAnimator.cancel();
                }

                stressTransitionAnimator = ValueAnimator.ofFloat(currentStress, targetStress);
                stressTransitionAnimator.setDuration(250);
                stressTransitionAnimator.addUpdateListener(animation -> {
                    Object value = animation.getAnimatedValue();
                    if (value instanceof Float) {
                        currentStress = (Float) value;
                        invalidate();
                    }
                });
                stressTransitionAnimator.start();
            }
        });
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (timeAnimator != null) timeAnimator.cancel();
        if (stressTransitionAnimator != null) stressTransitionAnimator.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;
        float cy = h * 0.62f; // Adjusted ground base for larger scale vector frame

        // 1. Background Chaos Loops
        if (currentStress > 0.1f) {
            drawProceduralTangles(canvas, cx, cy - 80f, true);
        }

        // 2. Clear scaled character components
        drawCharacter(canvas, cx, cy);

        // 3. Foreground Floating Notification Icons
        drawFloatingIcons(canvas, cx, cy);

        // 4. Foreground overlapping wraps
        if (currentStress > 0.1f) {
            drawProceduralTangles(canvas, cx, cy - 80f, false);
        }
    }

    private void drawCharacter(Canvas canvas, float cx, float cy) {
        // --- HAIR BUN (Scaled 1.2x) ---
        canvas.drawCircle(cx, cy - 252f, 29f, paintHair);

        // --- HEAD OVAL (Scaled 1.2x) ---
        RectF head = new RectF(cx - 46f, cy - 228f, cx + 46f, cy - 132f);
        canvas.drawOval(head, paintSkin);

        // --- HAIR TOP CAP (Scaled 1.2x) ---
        RectF hairCap = new RectF(cx - 48f, cy - 230f, cx + 48f, cy - 182f);
        canvas.drawOval(hairCap, paintHair);

        // --- FACE EXPRESSIONS ---
        drawFaceExpressions(canvas, cx, cy);

        // --- NECK (Scaled 1.2x) ---
        canvas.drawRect(cx - 13f, cy - 138f, cx + 13f, cy - 108f, paintSkin);

        // --- TORSO SHIRT (Scaled 1.2x) ---
        Path torso = new Path();
        torso.moveTo(cx - 46f, cy - 108f);
        torso.lineTo(cx + 46f, cy - 108f);
        torso.lineTo(cx + 55f, cy);
        torso.lineTo(cx - 55f, cy);
        torso.close();
        canvas.drawPath(torso, paintShirt);

        // --- HANDS & ARMS ---
        drawArmsByStress(canvas, cx, cy);

        // --- CROSS YOGA LEGS (Scaled 1.2x) ---
        RectF leftThigh = new RectF(cx - 150f, cy - 18f, cx + 12f, cy + 50f);
        canvas.drawOval(leftThigh, paintPants);

        RectF rightThigh = new RectF(cx - 12f, cy - 18f, cx + 150f, cy + 50f);
        canvas.drawOval(rightThigh, paintPants);

        canvas.drawCircle(cx - 126f, cy + 34f, 22f, paintPants);
        canvas.drawCircle(cx + 132f, cy + 34f, 22f, paintPants);
    }

    private void drawFaceExpressions(Canvas canvas, float cx, float cy) {
        paintFaceDetail.setStrokeWidth(4.0f);

        if (currentStress <= 3f) {
            // Calm
            canvas.drawArc(new RectF(cx - 24f, cy - 185f, cx - 10f, cy - 173f), 0, -180, false, paintFaceDetail);
            canvas.drawArc(new RectF(cx + 10f, cy - 185f, cx + 24f, cy - 173f), 0, -180, false, paintFaceDetail);
            canvas.drawArc(new RectF(cx - 8f, cy - 161f, cx + 8f, cy - 151f), 0, 180, false, paintFaceDetail);
        } else if (currentStress <= 7f) {
            // Tension
            canvas.drawLine(cx - 26f, cy - 180f, cx - 12f, cy - 178f, paintFaceDetail);
            canvas.drawLine(cx + 12f, cy - 178f, cx + 26f, cy - 180f, paintFaceDetail);
            canvas.drawLine(cx - 12f, cy - 156f, cx + 12f, cy - 156f, paintFaceDetail);
        } else {
            // Panic
            canvas.drawLine(cx - 26f, cy - 174f, cx - 12f, cy - 184f, paintFaceDetail);
            canvas.drawLine(cx + 12f, cy - 184f, cx + 26f, cy - 174f, paintFaceDetail);
            paintFaceDetail.setStyle(Paint.Style.FILL);
            canvas.drawOval(new RectF(cx - 11f, cy - 163f, cx + 11f, cy - 145f), paintFaceDetail);
            paintFaceDetail.setStyle(Paint.Style.STROKE);
        }
    }

    private void drawArmsByStress(Canvas canvas, float cx, float cy) {
        Paint armPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        armPaint.setColor(paintShirt.getColor());
        armPaint.setStyle(Paint.Style.STROKE);
        armPaint.setStrokeCap(Paint.Cap.ROUND);
        armPaint.setStrokeWidth(26f); // Slightly thicker arm dimensions

        Path leftArm = new Path();
        Path rightArm = new Path();

        if (currentStress <= 3f) {
            leftArm.moveTo(cx - 43f, cy - 96f);
            leftArm.quadTo(cx - 108f, cy - 48f, cx - 120f, cy + 14f);
            rightArm.moveTo(cx + 43f, cy - 96f);
            rightArm.quadTo(cx + 108f, cy - 48f, cx + 120f, cy + 14f);

            canvas.drawPath(leftArm, armPaint);
            canvas.drawPath(rightArm, armPaint);
            canvas.drawCircle(cx - 120f, cy + 14f, 13f, paintSkin);
            canvas.drawCircle(cx + 120f, cy + 14f, 13f, paintSkin);
        } else if (currentStress <= 7f) {
            leftArm.moveTo(cx - 43f, cy - 96f);
            leftArm.quadTo(cx - 84f, cy - 48f, cx - 38f, cy - 24f);
            rightArm.moveTo(cx + 43f, cy - 96f);
            rightArm.quadTo(cx + 84f, cy - 48f, cx + 38f, cy - 24f);

            canvas.drawPath(leftArm, armPaint);
            canvas.drawPath(rightArm, armPaint);
            canvas.drawCircle(cx - 38f, cy - 24f, 13f, paintSkin);
            canvas.drawCircle(cx + 38f, cy - 24f, 13f, paintSkin);
        } else {
            leftArm.moveTo(cx - 43f, cy - 96f);
            leftArm.cubicTo(cx - 96f, cy - 84f, cx - 24f, cy - 54f, cx + 34f, cy - 66f);
            rightArm.moveTo(cx + 43f, cy - 96f);
            rightArm.cubicTo(cx + 96f, cy - 84f, cx + 24f, cy - 54f, cx - 34f, cy - 66f);

            canvas.drawPath(leftArm, armPaint);
            canvas.drawPath(rightArm, armPaint);
            canvas.drawCircle(cx + 34f, cy - 66f, 12f, paintSkin);
            canvas.drawCircle(cx - 34f, cy - 66f, 12f, paintSkin);
        }
    }

    private void drawFloatingIcons(Canvas canvas, float cx, float cy) {
        float normalizedStress = currentStress / 10f;
        // Icons wobble and hover aggressively at peak stress
        float floatOffset = (float) Math.sin(timeTicker * 2.0f) * (8f + normalizedStress * 12f);
        float shakeOffset = (float) Math.cos(timeTicker * 4.5f) * (normalizedStress * 10f);

        canvas.save();
        canvas.translate(shakeOffset, floatOffset);

        // 1. Speech Bubble (Left Top)
        float bx = cx - 160f, by = cy - 200f;
        RectF bubbleRect = new RectF(bx - 22, by - 16, bx + 22, by + 12);
        canvas.drawRoundRect(bubbleRect, 10, 10, paintBubble);
        Path tail = new Path();
        tail.moveTo(bx - 10, by + 12);
        tail.lineTo(bx - 18, by + 24);
        tail.lineTo(bx + 2, by + 12);
        tail.close();
        canvas.drawPath(tail, paintBubble);
        paintText.setTextSize(18f);
        canvas.drawText("...", bx, by + 6, paintText);

        // 2. Blue Envelope (Right Top)
        float ex = cx + 150f, ey = cy - 170f;
        RectF envRect = new RectF(ex - 22, ey - 14, ex + 22, ey + 14);
        canvas.drawRoundRect(envRect, 6, 6, paintEnvelope);
        paintEnvelope.setStyle(Paint.Style.STROKE);
        paintEnvelope.setStrokeWidth(2.5f);
        paintEnvelope.setColor(Color.WHITE);
        canvas.drawLine(ex - 22, ey - 14, ex, ey + 2, paintEnvelope);
        canvas.drawLine(ex + 22, ey - 14, ex, ey + 2, paintEnvelope);
        paintEnvelope.setStyle(Paint.Style.FILL);
        paintEnvelope.setColor(Color.parseColor("#3B82F6")); // Reset

        // 3. Yellow Bell (Right Bottom)
        float ax = cx + 170f, ay = cy - 20f;
        Path bellPath = new Path();
        bellPath.moveTo(ax, ay - 20);
        bellPath.cubicTo(ax - 16, ay - 20, ax - 16, ay + 6, ax - 16, ay + 8);
        bellPath.lineTo(ax + 16, ay + 8);
        bellPath.cubicTo(ax + 16, ay + 6, ax + 16, ay - 20, ax, ay - 20);
        canvas.drawPath(bellPath, paintBell);
        canvas.drawCircle(ax, ay + 12, 5f, paintBell);

        // 4. Lightning Bolt (Left Bottom)
        float lx = cx - 180f, ly = cy - 40f;
        Path boltPath = new Path();
        boltPath.moveTo(lx + 6, ly - 22);
        boltPath.lineTo(lx - 5, ly - 2);
        boltPath.lineTo(lx + 2, ly - 2);
        boltPath.lineTo(lx - 6, ly + 22);
        boltPath.lineTo(lx + 8, ly + 2);
        boltPath.lineTo(lx - 1, ly + 2);
        boltPath.close();
        canvas.drawPath(boltPath, paintBolt);

        canvas.restore();
    }

    private void drawProceduralTangles(Canvas canvas, float centerOffsetX, float centerOffsetY, boolean isBgLayer) {
        float normalizedStress = currentStress / 10f;
        normalizedStress = Math.max(0f, Math.min(1f, normalizedStress));

        paintAnxietyLine.setStrokeWidth(3.5f + (normalizedStress * 6.5f));

        int strokeColor = blendColors(0xFFBACBC2, 0xFF181528, normalizedStress);
        paintAnxietyLine.setColor(strokeColor);

        float vibrationScale = 0f;
        if (normalizedStress > 0.75f) {
            vibrationScale = (normalizedStress - 0.75f) * 14f;
        }

        int totalStrands = 1;
        if (currentStress >= 4f) totalStrands = 2;
        if (currentStress >= 8f) totalStrands = 3;

        for (int lineIndex = 0; lineIndex < totalStrands; lineIndex++) {
            if (isBgLayer && lineIndex == 1) continue;
            if (!isBgLayer && lineIndex == 0) continue;

            Path proceduralPath = new Path();
            boolean initiated = false;

            int stepPoints = 100;
            for (int i = 0; i <= stepPoints; i++) {
                float angleRadian = (float) ((i / (float) stepPoints) * 2 * Math.PI);

                // Expanded base radius parameters for the scaled figure
                float initialRadius = 85f + (normalizedStress * 150f) + (lineIndex * 30f);

                float waveFrequency1 = 2f + (lineIndex * 0.5f);
                float waveFrequency2 = 4f + (normalizedStress * 5f);

                float motionSpeed1 = (timeTicker * 1.5f) + (lineIndex * 12f);
                float motionSpeed2 = (-timeTicker * 2.2f);

                float primaryWave = (float) Math.sin(angleRadian * waveFrequency1 + motionSpeed1) * (18f + normalizedStress * 30f);
                float subHarmonicChaos = (float) Math.cos(angleRadian * waveFrequency2 + motionSpeed2) * (normalizedStress * 40f);

                float totalRadius = initialRadius + primaryWave + subHarmonicChaos;
                if (totalRadius < 5f) totalRadius = 5f;

                float pointX = centerOffsetX + (float) Math.cos(angleRadian) * totalRadius * 1.35f;
                float pointY = centerOffsetY + (float) Math.sin(angleRadian) * totalRadius * 0.95f;

                if (vibrationScale > 0) {
                    pointX += (float) (Math.sin(timeTicker * 15f + i) * vibrationScale * 0.6f);
                    pointY += (float) (Math.cos(timeTicker * 18f - i) * vibrationScale * 0.6f);
                }

                if (!initiated) {
                    proceduralPath.moveTo(pointX, pointY);
                    initiated = true;
                } else {
                    proceduralPath.lineTo(pointX, pointY);
                }
            }
            proceduralPath.close();
            canvas.drawPath(proceduralPath, paintAnxietyLine);
        }
    }

    private int blendColors(int from, int to, float ratio) {
        int fa = (from >> 24) & 0xff, fr = (from >> 16) & 0xff, fg = (from >> 8) & 0xff, fb = from & 0xff;
        int ta = (to >> 24) & 0xff, tr = (to >> 16) & 0xff, tg = (to >> 8) & 0xff, tb = to & 0xff;
        return ((int) (fa + (ta - fa) * ratio) & 0xff) << 24
                | ((int) (fr + (tr - fr) * ratio) & 0xff) << 16
                | ((int) (fg + (tg - fg) * ratio) & 0xff) << 8
                | ((int) (fb + (tb - fb) * ratio) & 0xff);
    }
}