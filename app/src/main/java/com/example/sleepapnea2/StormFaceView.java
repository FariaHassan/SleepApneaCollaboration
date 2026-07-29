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
import android.view.animation.AccelerateDecelerateInterpolator;

/**
 * Draws a distressed face.
 * When selected: storm clouds expand above the face and a lightning bolt flashes.
 * When deselected: clouds and bolt fade out.
 */
public class StormFaceView extends View {

    private final Paint paintFace   = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintFeat   = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintCloud  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintBolt   = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean selected     = false;
    private float   stormAlpha   = 0f;   // 0–1
    private float   boltFlash    = 0f;   // 0–1 (flickers)
    private float   cloudScale   = 0f;   // 0–1 (grows in)

    private ValueAnimator stormAnim;
    private ValueAnimator boltAnim;

    public StormFaceView(Context context) { super(context); }
    public StormFaceView(Context context, AttributeSet attrs) { super(context, attrs); }

    public void setSelected(boolean sel) {
        if (this.selected == sel) return;
        this.selected = sel;

        if (stormAnim != null) stormAnim.cancel();
        if (boltAnim  != null) boltAnim.cancel();

        stormAnim = ValueAnimator.ofFloat(stormAlpha, sel ? 1f : 0f);
        stormAnim.setDuration(400);
        stormAnim.setInterpolator(new AccelerateDecelerateInterpolator());
        stormAnim.addUpdateListener(a -> {
            stormAlpha  = (float) a.getAnimatedValue();
            cloudScale  = stormAlpha;
            invalidate();
        });
        stormAnim.start();

        if (sel) {
            // Lightning flicker
            boltAnim = ValueAnimator.ofFloat(0f, 1f, 0.2f, 1f, 0f);
            boltAnim.setDuration(800);
            boltAnim.setRepeatCount(ValueAnimator.INFINITE);
            boltAnim.setRepeatMode(ValueAnimator.RESTART);
            boltAnim.addUpdateListener(a -> { boltFlash = (float) a.getAnimatedValue(); invalidate(); });
            boltAnim.start();
        } else {
            boltFlash = 0f;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (stormAnim != null) stormAnim.cancel();
        if (boltAnim  != null) boltAnim.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f + (stormAlpha * h * 0.06f); // face shifts down slightly
        float r  = Math.min(w, h) * 0.34f;

        // Storm clouds (above face)
        if (stormAlpha > 0f) {
            drawStormClouds(canvas, cx, cy - r - 4f, r, stormAlpha);
        }

        // Face circle
        paintFace.setColor(Color.parseColor("#E53935"));
        paintFace.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy, r, paintFace);

        // Eyes — X eyes (distressed)
        paintFeat.setColor(Color.parseColor("#3E2723"));
        paintFeat.setStyle(Paint.Style.STROKE);
        paintFeat.setStrokeWidth(2.5f);
        paintFeat.setStrokeCap(Paint.Cap.ROUND);
        float ex = r * 0.28f, ey = r * 0.14f, es = r * 0.10f;
        // Left X
        canvas.drawLine(cx - ex - es, cy - ey - es, cx - ex + es, cy - ey + es, paintFeat);
        canvas.drawLine(cx - ex + es, cy - ey - es, cx - ex - es, cy - ey + es, paintFeat);
        // Right X
        canvas.drawLine(cx + ex - es, cy - ey - es, cx + ex + es, cy - ey + es, paintFeat);
        canvas.drawLine(cx + ex + es, cy - ey - es, cx + ex - es, cy - ey + es, paintFeat);

        // Eyebrows — sharp downward V
        paintFeat.setStrokeWidth(3f);
        canvas.drawLine(cx - r * 0.50f, cy - r * 0.38f, cx - r * 0.22f, cy - r * 0.26f, paintFeat);
        canvas.drawLine(cx + r * 0.22f, cy - r * 0.26f, cx + r * 0.50f, cy - r * 0.38f, paintFeat);

        // Mouth — wavy distressed
        paintFeat.setStrokeWidth(2.8f);
        Path mouth = new Path();
        mouth.moveTo(cx - r * 0.35f, cy + r * 0.28f);
        mouth.cubicTo(cx - r * 0.15f, cy + r * 0.42f,
                      cx + r * 0.15f, cy + r * 0.14f,
                      cx + r * 0.35f, cy + r * 0.28f);
        canvas.drawPath(mouth, paintFeat);

        // Lightning bolt flash
        if (boltFlash > 0f && stormAlpha > 0f) {
            drawLightning(canvas, cx + r * 0.55f, cy - r - 2f, r * 0.28f, boltFlash * stormAlpha);
        }
    }

    private void drawStormClouds(Canvas canvas, float cx, float top, float r, float alpha) {
        paintCloud.setStyle(Paint.Style.FILL);
        paintCloud.setColor(Color.parseColor("#78909C"));
        paintCloud.setAlpha((int)(alpha * 210));

        float s = cloudScale;
        canvas.save();
        canvas.scale(s, s, cx, top);

        // Main cloud body
        canvas.drawCircle(cx,        top,        r * 0.30f, paintCloud);
        canvas.drawCircle(cx - r * 0.22f, top + r * 0.08f, r * 0.22f, paintCloud);
        canvas.drawCircle(cx + r * 0.22f, top + r * 0.08f, r * 0.22f, paintCloud);
        // Fill bottom
        RectF fill = new RectF(cx - r * 0.44f, top, cx + r * 0.44f, top + r * 0.28f);
        canvas.drawRect(fill, paintCloud);

        canvas.restore();
    }

    private void drawLightning(Canvas canvas, float x, float y, float size, float alpha) {
        paintBolt.setColor(Color.parseColor("#FFC107"));
        paintBolt.setStyle(Paint.Style.FILL);
        paintBolt.setAlpha((int)(alpha * 255));

        Path bolt = new Path();
        bolt.moveTo(x + size * 0.3f,  y);
        bolt.lineTo(x - size * 0.1f,  y + size * 0.55f);
        bolt.lineTo(x + size * 0.15f, y + size * 0.55f);
        bolt.lineTo(x - size * 0.3f,  y + size * 1.2f);
        bolt.lineTo(x + size * 0.55f, y + size * 0.45f);
        bolt.lineTo(x + size * 0.15f, y + size * 0.45f);
        bolt.lineTo(x + size * 0.55f, y);
        bolt.close();
        canvas.drawPath(bolt, paintBolt);
    }
}
