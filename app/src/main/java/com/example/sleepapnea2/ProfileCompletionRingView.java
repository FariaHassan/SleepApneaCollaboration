package com.example.sleepapnea2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * A ring that fills as the user's profile fills.
 *
 * It sits behind the avatar, so the empty part of the ring is a quiet nudge
 * to go finish the profile — and the profile matters here, because BMI and
 * the sleep goal feed the model and the goal circles respectively.
 *
 * Transparent in the middle by design: put ProfileAvatarView inside the same
 * FrameLayout and it shows through.
 */
public class ProfileCompletionRingView extends View {

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint   = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    private float progress = 0f;        // 0..1, animated
    private float target = 0f;
    private ValueAnimator anim;

    public ProfileCompletionRingView(Context c) { super(c); init(); }
    public ProfileCompletionRingView(Context c, AttributeSet a) { super(c, a); init(); }
    public ProfileCompletionRingView(Context c, AttributeSet a, int s) { super(c, a, s); init(); }

    private void init() {
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(dp(4f));
        trackPaint.setColor(Color.parseColor("#3A3163"));

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(dp(4f));
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    /** @param fraction 0..1 of profile fields filled */
    public void setProgress(float fraction) {
        target = Math.max(0f, Math.min(1f, fraction));

        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(0f, target);
        anim.setDuration(900);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float inset = arcPaint.getStrokeWidth() / 2f + dp(1f);
        oval.set(inset, inset, getWidth() - inset, getHeight() - inset);

        canvas.drawOval(oval, trackPaint);

        if (progress > 0f) {
            arcPaint.setColor(colorFor(target));
            // starts at the top and sweeps clockwise
            canvas.drawArc(oval, -90f, 360f * progress, false, arcPaint);
        }
    }

    private int colorFor(float f) {
        if (f >= 0.999f) return Color.parseColor("#10B981");
        if (f >= 0.6f)   return Color.parseColor("#A78BFA");
        return Color.parseColor("#ffbf65");
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        super.onDetachedFromWindow();
    }
}
