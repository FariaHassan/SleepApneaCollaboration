package com.example.sleepapnea2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

/**
 * Draws a face representing BIPOLAR mood swings.
 * Left half = elevated (warm/bright), right half = low (cool/muted).
 * When selected: the dividing line gently animates left-right, and
 * the halves pulse in brightness, suggesting shifting states.
 */
public class BipolarFaceView extends View {

    private final Paint paintLeft  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintRight = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintFeat  = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean selected = false;
    private float   shift    = 0f; // -1..1, divider sway
    private float   scalePop = 1f;

    private ValueAnimator shiftAnim;
    private ValueAnimator popAnim;

    public BipolarFaceView(Context context) { super(context); }
    public BipolarFaceView(Context context, AttributeSet attrs) { super(context, attrs); }

    public void setSelected(boolean sel) {
        if (this.selected == sel) return;
        this.selected = sel;

        if (shiftAnim != null) shiftAnim.cancel();
        if (popAnim   != null) popAnim.cancel();

        if (sel) {
            shiftAnim = ValueAnimator.ofFloat(0f, 1f, -1f, 0f);
            shiftAnim.setDuration(1600);
            shiftAnim.setRepeatCount(ValueAnimator.INFINITE);
            shiftAnim.setInterpolator(new AccelerateDecelerateInterpolator());
            shiftAnim.addUpdateListener(a -> { shift = (float) a.getAnimatedValue(); invalidate(); });
            shiftAnim.start();

            popAnim = ValueAnimator.ofFloat(1f, 1.15f, 1f);
            popAnim.setDuration(350);
            popAnim.addUpdateListener(a -> { scalePop = (float) a.getAnimatedValue(); invalidate(); });
            popAnim.start();
        } else {
            shift = 0f;
            scalePop = 1f;
            invalidate();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (shiftAnim != null) shiftAnim.cancel();
        if (popAnim   != null) popAnim.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float r = Math.min(w, h) * 0.36f;

        canvas.save();
        canvas.scale(scalePop, scalePop, cx, cy);

        // Clip circle for the whole face, then paint two halves with a wavy divider
        canvas.save();
        Path clip = new Path();
        clip.addCircle(cx, cy, r, Path.Direction.CW);
        canvas.clipPath(clip);

        float wave = shift * r * 0.18f;

        // Left half (elevated / warm)
        paintLeft.setColor(Color.parseColor("#FFB300"));
        Path leftPath = new Path();
        leftPath.moveTo(cx, cy - r);
        leftPath.quadTo(cx + wave, cy, cx, cy + r);
        leftPath.lineTo(cx - r, cy + r);
        leftPath.lineTo(cx - r, cy - r);
        leftPath.close();
        canvas.drawPath(leftPath, paintLeft);

        // Right half (low / cool)
        paintRight.setColor(Color.parseColor("#5C6BC0"));
        Path rightPath = new Path();
        rightPath.moveTo(cx, cy - r);
        rightPath.quadTo(cx + wave, cy, cx, cy + r);
        rightPath.lineTo(cx + r, cy + r);
        rightPath.lineTo(cx + r, cy - r);
        rightPath.close();
        canvas.drawPath(rightPath, paintRight);

        canvas.restore(); // end clip

        // Eyes
        paintFeat.setStyle(Paint.Style.FILL);
        paintFeat.setColor(Color.parseColor("#4E342E"));
        canvas.drawCircle(cx - r * 0.30f, cy - r * 0.08f, r * 0.09f, paintFeat);
        canvas.drawCircle(cx + r * 0.30f, cy - r * 0.08f, r * 0.09f, paintFeat);

        // Mouth - left side turns up (elevated), right side turns down (low)
        paintFeat.setStyle(Paint.Style.STROKE);
        paintFeat.setStrokeWidth(2.6f);
        paintFeat.setStrokeCap(Paint.Cap.ROUND);
        Path mouth = new Path();
        mouth.moveTo(cx - r * 0.30f, cy + r * 0.28f);
        mouth.quadTo(cx, cy + r * 0.42f, cx, cy + r * 0.30f);
        mouth.quadTo(cx, cy + r * 0.18f, cx + r * 0.30f, cy + r * 0.34f);
        canvas.drawPath(mouth, paintFeat);

        canvas.restore(); // end scale
    }
}