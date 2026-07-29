package com.example.sleepapnea2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/**
 * Draws a face representing DEPRESSION.
 * When selected: a slow, heavy rain cloud settles above the face and
 * raindrops fall gently. Motion is deliberately slow/muted, unlike the
 * sharp storm used for acute distress elsewhere in the app.
 */
public class DepressionFaceView extends View {

    private final Paint paintFace  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintFeat  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintCloud = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintDrop  = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean selected   = false;
    private float   cloudAlpha = 0f; // 0-1
    private float   dropPhase  = 0f; // 0-1 loop

    private ValueAnimator cloudAnim;
    private ValueAnimator dropAnim;

    public DepressionFaceView(Context context) { super(context); }
    public DepressionFaceView(Context context, AttributeSet attrs) { super(context, attrs); }

    public void setSelected(boolean sel) {
        if (this.selected == sel) return;
        this.selected = sel;

        if (cloudAnim != null) cloudAnim.cancel();
        if (dropAnim  != null) dropAnim.cancel();

        cloudAnim = ValueAnimator.ofFloat(cloudAlpha, sel ? 1f : 0f);
        cloudAnim.setDuration(600);
        cloudAnim.setInterpolator(new AccelerateDecelerateInterpolator());
        cloudAnim.addUpdateListener(a -> { cloudAlpha = (float) a.getAnimatedValue(); invalidate(); });
        cloudAnim.start();

        if (sel) {
            dropAnim = ValueAnimator.ofFloat(0f, 1f);
            dropAnim.setDuration(1400);
            dropAnim.setRepeatCount(ValueAnimator.INFINITE);
            dropAnim.setInterpolator(new LinearInterpolator());
            dropAnim.addUpdateListener(a -> { dropPhase = (float) a.getAnimatedValue(); invalidate(); });
            dropAnim.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (cloudAnim != null) cloudAnim.cancel();
        if (dropAnim  != null) dropAnim.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f + cloudAlpha * h * 0.05f;
        float r = Math.min(w, h) * 0.32f;

        if (cloudAlpha > 0f) {
            drawCloudAndRain(canvas, cx, cy - r - 6f, r, cloudAlpha);
        }

        // Face circle
        paintFace.setStyle(Paint.Style.FILL);
        paintFace.setColor(Color.parseColor("#90A4AE"));
        canvas.drawCircle(cx, cy, r, paintFace);

        // Eyes - downcast, half-lidded (short lines instead of dots)
        paintFeat.setColor(Color.parseColor("#37474F"));
        paintFeat.setStyle(Paint.Style.STROKE);
        paintFeat.setStrokeWidth(2.4f);
        paintFeat.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(cx - r * 0.38f, cy - r * 0.08f, cx - r * 0.18f, cy - r * 0.10f, paintFeat);
        canvas.drawLine(cx + r * 0.18f, cy - r * 0.10f, cx + r * 0.38f, cy - r * 0.08f, paintFeat);

        // Mouth - gentle downward curve
        RectF frownRect = new RectF(cx - r * 0.32f, cy + r * 0.12f, cx + r * 0.32f, cy + r * 0.48f);
        canvas.drawArc(frownRect, 200, 140, false, paintFeat);
    }

    private void drawCloudAndRain(Canvas canvas, float cx, float top, float r, float alpha) {
        paintCloud.setStyle(Paint.Style.FILL);
        paintCloud.setColor(Color.parseColor("#78909C"));
        paintCloud.setAlpha((int) (alpha * 220));

        canvas.drawCircle(cx, top, r * 0.26f, paintCloud);
        canvas.drawCircle(cx - r * 0.20f, top + r * 0.06f, r * 0.20f, paintCloud);
        canvas.drawCircle(cx + r * 0.20f, top + r * 0.06f, r * 0.20f, paintCloud);
        RectF fill = new RectF(cx - r * 0.40f, top, cx + r * 0.40f, top + r * 0.24f);
        canvas.drawRect(fill, paintCloud);

        // Slow, thin raindrops
        paintDrop.setStyle(Paint.Style.STROKE);
        paintDrop.setStrokeWidth(2f);
        paintDrop.setStrokeCap(Paint.Cap.ROUND);
        paintDrop.setColor(Color.parseColor("#546E7A"));
        paintDrop.setAlpha((int) (alpha * 200));

        float[] offsets = { 0f, 0.33f, 0.66f };
        float[] dx = { -r * 0.22f, 0f, r * 0.22f };
        for (int i = 0; i < offsets.length; i++) {
            float t = (dropPhase + offsets[i]) % 1f;
            float y1 = top + r * 0.30f + t * r * 0.55f;
            float y2 = y1 + r * 0.14f;
            canvas.drawLine(cx + dx[i], y1, cx + dx[i], y2, paintDrop);
        }
    }
}