package com.example.sleepapnea2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.OvershootInterpolator;

/**
 * Draws a calm, neutral face for "None of these apply".
 * When selected: a soft glow ring settles in and the face gently bounces once.
 * Intentionally the least dramatic animation of the set.
 */
public class NoneFaceView extends View {

    private final Paint paintFace = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintFeat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintGlow = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean selected  = false;
    private float   glowAlpha = 0f;
    private float   bounce    = 1f;

    private ValueAnimator glowAnim;
    private ValueAnimator bounceAnim;

    public NoneFaceView(Context context) { super(context); }
    public NoneFaceView(Context context, AttributeSet attrs) { super(context, attrs); }

    public void setSelected(boolean sel) {
        if (this.selected == sel) return;
        this.selected = sel;

        if (glowAnim   != null) glowAnim.cancel();
        if (bounceAnim != null) bounceAnim.cancel();

        glowAnim = ValueAnimator.ofFloat(glowAlpha, sel ? 1f : 0f);
        glowAnim.setDuration(300);
        glowAnim.addUpdateListener(a -> { glowAlpha = (float) a.getAnimatedValue(); invalidate(); });
        glowAnim.start();

        if (sel) {
            bounceAnim = ValueAnimator.ofFloat(1f, 1.12f, 1f);
            bounceAnim.setDuration(320);
            bounceAnim.setInterpolator(new OvershootInterpolator(1.5f));
            bounceAnim.addUpdateListener(a -> { bounce = (float) a.getAnimatedValue(); invalidate(); });
            bounceAnim.start();
        } else {
            bounce = 1f;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (glowAnim   != null) glowAnim.cancel();
        if (bounceAnim != null) bounceAnim.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float r = Math.min(w, h) * 0.34f;

        canvas.save();
        canvas.scale(bounce, bounce, cx, cy);

        if (glowAlpha > 0f) {
            paintGlow.setStyle(Paint.Style.STROKE);
            paintGlow.setStrokeWidth(3f);
            paintGlow.setColor(Color.parseColor("#66BB6A"));
            paintGlow.setAlpha((int) (glowAlpha * 160));
            canvas.drawCircle(cx, cy, r + 6f, paintGlow);
        }

        // Face circle
        paintFace.setStyle(Paint.Style.FILL);
        paintFace.setColor(Color.parseColor("#81C784"));
        canvas.drawCircle(cx, cy, r, paintFace);

        // Eyes
        paintFeat.setColor(Color.parseColor("#2E7D32"));
        paintFeat.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx - r * 0.28f, cy - r * 0.10f, r * 0.09f, paintFeat);
        canvas.drawCircle(cx + r * 0.28f, cy - r * 0.10f, r * 0.09f, paintFeat);

        // Mouth - relaxed, even smile
        paintFeat.setStyle(Paint.Style.STROKE);
        paintFeat.setStrokeWidth(2.6f);
        paintFeat.setStrokeCap(Paint.Cap.ROUND);
        RectF smileRect = new RectF(cx - r * 0.30f, cy - r * 0.02f, cx + r * 0.30f, cy + r * 0.34f);
        canvas.drawArc(smileRect, 15, 150, false, paintFeat);

        canvas.restore();
    }
}