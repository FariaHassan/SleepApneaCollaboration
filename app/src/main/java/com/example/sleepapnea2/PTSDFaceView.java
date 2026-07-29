package com.example.sleepapnea2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/**
 * Draws a face representing PTSD.
 * When selected: a brief white "flash" overlay flickers irregularly
 * (evokes an intrusive flashback) and settles into a startled expression.
 */
public class PTSDFaceView extends View {

    private final Paint paintFace  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintFeat  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintFlash = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean selected  = false;
    private float   flashAlpha = 0f;
    private float   startle    = 0f; // 0-1, widens eyes / raises brows

    private ValueAnimator flashAnim;
    private ValueAnimator startleAnim;

    public PTSDFaceView(Context context) { super(context); }
    public PTSDFaceView(Context context, AttributeSet attrs) { super(context, attrs); }

    public void setSelected(boolean sel) {
        if (this.selected == sel) return;
        this.selected = sel;

        if (flashAnim   != null) flashAnim.cancel();
        if (startleAnim != null) startleAnim.cancel();

        startleAnim = ValueAnimator.ofFloat(startle, sel ? 1f : 0f);
        startleAnim.setDuration(220);
        startleAnim.addUpdateListener(a -> { startle = (float) a.getAnimatedValue(); invalidate(); });
        startleAnim.start();

        if (sel) {
            // Irregular flicker: two quick flashes then fade, not a smooth loop
            flashAnim = ValueAnimator.ofFloat(0f, 0.55f, 0f, 0.35f, 0f);
            flashAnim.setDuration(500);
            flashAnim.addUpdateListener(a -> { flashAlpha = (float) a.getAnimatedValue(); invalidate(); });
            flashAnim.start();
        } else {
            flashAlpha = 0f;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (flashAnim   != null) flashAnim.cancel();
        if (startleAnim != null) startleAnim.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float r = Math.min(w, h) * 0.34f;

        // Face circle
        paintFace.setStyle(Paint.Style.FILL);
        paintFace.setColor(Color.parseColor("#607D8B"));
        canvas.drawCircle(cx, cy, r, paintFace);

        // Eyebrows - raised (startled), interpolated by "startle"
        paintFeat.setColor(Color.parseColor("#263238"));
        paintFeat.setStyle(Paint.Style.STROKE);
        paintFeat.setStrokeWidth(2.6f);
        paintFeat.setStrokeCap(Paint.Cap.ROUND);
        float lift = startle * r * 0.10f;
        canvas.drawLine(cx - r * 0.48f, cy - r * 0.32f - lift, cx - r * 0.16f, cy - r * 0.30f - lift, paintFeat);
        canvas.drawLine(cx + r * 0.16f, cy - r * 0.30f - lift, cx + r * 0.48f, cy - r * 0.32f - lift, paintFeat);

        // Eyes - widen with startle
        paintFeat.setStyle(Paint.Style.FILL);
        float eyeR = r * (0.08f + startle * 0.05f);
        canvas.drawCircle(cx - r * 0.28f, cy - r * 0.10f, eyeR, paintFeat);
        canvas.drawCircle(cx + r * 0.28f, cy - r * 0.10f, eyeR, paintFeat);

        // Mouth - tight, slightly open
        paintFeat.setStyle(Paint.Style.STROKE);
        paintFeat.setStrokeWidth(2.6f);
        canvas.drawLine(cx - r * 0.16f, cy + r * 0.32f, cx + r * 0.16f, cy + r * 0.32f, paintFeat);

        // Flash overlay - circular, clipped to face
        if (flashAlpha > 0f) {
            paintFlash.setColor(Color.WHITE);
            paintFlash.setAlpha((int) (flashAlpha * 255));
            canvas.drawCircle(cx, cy, r, paintFlash);
        }
    }
}