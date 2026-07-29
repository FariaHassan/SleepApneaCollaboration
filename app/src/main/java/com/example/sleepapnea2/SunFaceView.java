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

/**
 * Draws a smiling sun face.
 * When selected: rays animate outward and pulse, then settle.
 * When deselected: rays retract back in.
 */
public class SunFaceView extends View {

    private final Paint paintSun   = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintRay   = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintFace  = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean selected = false;
    private float rayLength  = 0f;   // 0 = no rays, 1 = full rays
    private float pulseScale = 1f;

    private ValueAnimator rayAnimator;
    private ValueAnimator pulseAnimator;

    public SunFaceView(Context context) { super(context); }
    public SunFaceView(Context context, AttributeSet attrs) { super(context, attrs); }

    public void setSelected(boolean sel) {
        if (this.selected == sel) return;
        this.selected = sel;

        if (rayAnimator != null) rayAnimator.cancel();
        if (pulseAnimator != null) pulseAnimator.cancel();

        rayAnimator = ValueAnimator.ofFloat(rayLength, sel ? 1f : 0f);
        rayAnimator.setDuration(350);
        rayAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        rayAnimator.addUpdateListener(a -> { rayLength = (float) a.getAnimatedValue(); invalidate(); });
        rayAnimator.start();

        if (sel) {
            pulseAnimator = ValueAnimator.ofFloat(1f, 1.18f, 1f);
            pulseAnimator.setDuration(500);
            pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
            pulseAnimator.addUpdateListener(a -> { pulseScale = (float) a.getAnimatedValue(); invalidate(); });
            pulseAnimator.start();
        } else {
            pulseScale = 1f;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (rayAnimator != null)   rayAnimator.cancel();
        if (pulseAnimator != null) pulseAnimator.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float r = Math.min(w, h) * 0.30f;

        canvas.save();
        canvas.scale(pulseScale, pulseScale, cx, cy);

        // Rays
        if (rayLength > 0f) {
            paintRay.setColor(Color.parseColor("#FFC107"));
            paintRay.setStyle(Paint.Style.STROKE);
            paintRay.setStrokeWidth(3.5f);
            paintRay.setStrokeCap(Paint.Cap.ROUND);
            paintRay.setAlpha((int)(rayLength * 255));
            int numRays = 8;
            float innerR = r + 5f;
            float outerR = r + 5f + 10f * rayLength;
            for (int i = 0; i < numRays; i++) {
                double angle = Math.PI * 2 * i / numRays;
                float x1 = cx + (float) Math.cos(angle) * innerR;
                float y1 = cy + (float) Math.sin(angle) * innerR;
                float x2 = cx + (float) Math.cos(angle) * outerR;
                float y2 = cy + (float) Math.sin(angle) * outerR;
                canvas.drawLine(x1, y1, x2, y2, paintRay);
            }
        }

        // Sun circle
        paintSun.setColor(selected ? Color.parseColor("#FFC107") : Color.parseColor("#FFD54F"));
        paintSun.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy, r, paintSun);

        // Eyes
        paintFace.setColor(Color.parseColor("#5D4037"));
        paintFace.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx - r * 0.28f, cy - r * 0.1f, r * 0.10f, paintFace);
        canvas.drawCircle(cx + r * 0.28f, cy - r * 0.1f, r * 0.10f, paintFace);

        // Smile
        paintFace.setStyle(Paint.Style.STROKE);
        paintFace.setStrokeWidth(2.8f);
        paintFace.setStrokeCap(Paint.Cap.ROUND);
        RectF smileRect = new RectF(cx - r * 0.35f, cy - r * 0.05f, cx + r * 0.35f, cy + r * 0.45f);
        canvas.drawArc(smileRect, 10, 160, false, paintFace);

        canvas.restore();
    }
}
