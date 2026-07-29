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
 * Draws a face for TENSE (neutral mouth) or STRESSED (frown).
 * On selection, the face bounces in scale and brow furrows animate.
 * Mode is set via the "tag" attribute: "tense" or "stressed".
 */
public class EmotionFaceView extends View {

    private final Paint paintFace  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintFeat  = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean selected   = false;
    private float   browAngle  = 0f;   // 0 = flat, 1 = fully furrowed
    private float   bounceScale = 1f;
    private String  mode       = "tense"; // "tense" | "stressed"

    private ValueAnimator browAnim;
    private ValueAnimator bounceAnim;

    public EmotionFaceView(Context context) { super(context); init(context, null); }
    public EmotionFaceView(Context context, AttributeSet attrs) { super(context, attrs); init(context, attrs); }

    private void init(Context ctx, AttributeSet attrs) {
        Object tag = getTag();
        if (tag != null) mode = tag.toString();
    }

    public void setMode(String m) { this.mode = m; invalidate(); }

    public void setSelected(boolean sel) {
        if (this.selected == sel) return;
        this.selected = sel;

        if (browAnim  != null) browAnim.cancel();
        if (bounceAnim != null) bounceAnim.cancel();

        browAnim = ValueAnimator.ofFloat(browAngle, sel ? 1f : 0f);
        browAnim.setDuration(300);
        browAnim.addUpdateListener(a -> { browAngle = (float) a.getAnimatedValue(); invalidate(); });
        browAnim.start();

        if (sel) {
            bounceAnim = ValueAnimator.ofFloat(1f, 1.22f, 1f);
            bounceAnim.setDuration(400);
            bounceAnim.setInterpolator(new OvershootInterpolator(2f));
            bounceAnim.addUpdateListener(a -> { bounceScale = (float) a.getAnimatedValue(); invalidate(); });
            bounceAnim.start();
        } else {
            bounceScale = 1f;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (browAnim  != null) browAnim.cancel();
        if (bounceAnim != null) bounceAnim.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float r = Math.min(w, h) * 0.38f;

        canvas.save();
        canvas.scale(bounceScale, bounceScale, cx, cy);

        // Face circle
        boolean isTense    = "tense".equals(mode);
        boolean isStressed = "stressed".equals(mode);
        paintFace.setStyle(Paint.Style.FILL);
        paintFace.setColor(isTense
                ? Color.parseColor("#FFB300")
                : Color.parseColor("#FF7043"));
        canvas.drawCircle(cx, cy, r, paintFace);

        // Eyes
        paintFeat.setColor(Color.parseColor("#4E342E"));
        paintFeat.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx - r * 0.30f, cy - r * 0.12f, r * 0.09f, paintFeat);
        canvas.drawCircle(cx + r * 0.30f, cy - r * 0.12f, r * 0.09f, paintFeat);

        // Eyebrows (furrow inward when selected)
        paintFeat.setStyle(Paint.Style.STROKE);
        paintFeat.setStrokeWidth(2.5f);
        paintFeat.setStrokeCap(Paint.Cap.ROUND);
        float browDip = browAngle * r * 0.14f;
        // Left brow
        canvas.drawLine(cx - r * 0.50f, cy - r * 0.36f,
                        cx - r * 0.14f, cy - r * 0.36f + browDip, paintFeat);
        // Right brow
        canvas.drawLine(cx + r * 0.14f, cy - r * 0.36f + browDip,
                        cx + r * 0.50f, cy - r * 0.36f, paintFeat);

        // Mouth
        paintFeat.setStyle(Paint.Style.STROKE);
        paintFeat.setStrokeWidth(2.8f);
        paintFeat.setStrokeCap(Paint.Cap.ROUND);

        if (isTense) {
            // Straight neutral line
            canvas.drawLine(cx - r * 0.30f, cy + r * 0.30f,
                            cx + r * 0.30f, cy + r * 0.30f, paintFeat);
        } else {
            // Frown
            RectF frownRect = new RectF(cx - r * 0.35f, cy + r * 0.10f,
                                        cx + r * 0.35f, cy + r * 0.55f);
            canvas.drawArc(frownRect, 190, 160, false, paintFeat);
        }

        canvas.restore();
    }
}
