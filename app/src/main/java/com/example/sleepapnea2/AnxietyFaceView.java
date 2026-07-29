package com.example.sleepapnea2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Draws a face representing ANXIETY.
 * When selected: quick tremor/jitter on the face + expanding pulse rings
 * (racing-heartbeat feel) that loop while selected.
 */
public class AnxietyFaceView extends View {

    private final Paint paintFace = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintFeat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintRing = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean selected = false;
    private float jitterX = 0f;
    private float pulseProgress = 0f; // 0-1 loop, drives ring expansion

    private ValueAnimator jitterAnim;
    private ValueAnimator pulseAnim;

    public AnxietyFaceView(Context context) { super(context); }
    public AnxietyFaceView(Context context, AttributeSet attrs) { super(context, attrs); }

    public void setSelected(boolean sel) {
        if (this.selected == sel) return;
        this.selected = sel;

        if (jitterAnim != null) jitterAnim.cancel();
        if (pulseAnim  != null) pulseAnim.cancel();

        if (sel) {
            jitterAnim = ValueAnimator.ofFloat(0f, 1f, -1f, 0.6f, -0.6f, 0f);
            jitterAnim.setDuration(260);
            jitterAnim.addUpdateListener(a -> { jitterX = (float) a.getAnimatedValue(); invalidate(); });
            jitterAnim.start();

            pulseAnim = ValueAnimator.ofFloat(0f, 1f);
            pulseAnim.setDuration(900);
            pulseAnim.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnim.setInterpolator(new LinearInterpolator());
            pulseAnim.addUpdateListener(a -> { pulseProgress = (float) a.getAnimatedValue(); invalidate(); });
            pulseAnim.start();
        } else {
            jitterX = 0f;
            pulseProgress = 0f;
            invalidate();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (jitterAnim != null) jitterAnim.cancel();
        if (pulseAnim  != null) pulseAnim.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f + jitterX * (w * 0.02f), cy = h / 2f;
        float r = Math.min(w, h) * 0.32f;

        // Pulse rings (two, offset in phase) while selected
        if (selected) {
            paintRing.setStyle(Paint.Style.STROKE);
            paintRing.setStrokeWidth(2.2f);
            paintRing.setColor(Color.parseColor("#7E57C2"));
            drawPulseRing(canvas, cx, cy, r, pulseProgress);
            drawPulseRing(canvas, cx, cy, r, (pulseProgress + 0.5f) % 1f);
        }

        // Face circle
        paintFace.setStyle(Paint.Style.FILL);
        paintFace.setColor(Color.parseColor("#9575CD"));
        canvas.drawCircle(cx, cy, r, paintFace);

        // Eyes - wide, alert
        paintFeat.setColor(Color.parseColor("#311B92"));
        paintFeat.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx - r * 0.30f, cy - r * 0.10f, r * 0.13f, paintFeat);
        canvas.drawCircle(cx + r * 0.30f, cy - r * 0.10f, r * 0.13f, paintFeat);
        paintFeat.setColor(Color.WHITE);
        canvas.drawCircle(cx - r * 0.27f, cy - r * 0.14f, r * 0.04f, paintFeat);
        canvas.drawCircle(cx + r * 0.33f, cy - r * 0.14f, r * 0.04f, paintFeat);

        // Mouth - small tense wavy line
        paintFeat.setColor(Color.parseColor("#311B92"));
        paintFeat.setStyle(Paint.Style.STROKE);
        paintFeat.setStrokeWidth(2.6f);
        paintFeat.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(cx - r * 0.22f, cy + r * 0.32f, cx + r * 0.22f, cy + r * 0.32f, paintFeat);
    }

    private void drawPulseRing(Canvas canvas, float cx, float cy, float baseR, float t) {
        float ringR = baseR + t * baseR * 0.55f;
        paintRing.setAlpha((int) ((1f - t) * 180));
        canvas.drawCircle(cx, cy, ringR, paintRing);
    }
}