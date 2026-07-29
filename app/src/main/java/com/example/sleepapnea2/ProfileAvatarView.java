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
 * A small, self-contained animated avatar drawn entirely in code (no image
 * assets required). The look changes with gender ("male" / "female") — mainly
 * the hairstyle and accent colour — and it idles with a gentle breathing
 * scale, a slow vertical bob, and a soft pulsing glow ring behind the head.
 *
 * Usage:  avatar.setGender("female");
 */
public class ProfileAvatarView extends View {

    private static final int SKIN  = Color.parseColor("#F0C9A0");
    private static final int HAIR  = Color.parseColor("#3C2A21");
    private static final int LINE  = Color.parseColor("#2B2B2B");

    private final Paint paintGlow  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintDisc  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintSkin  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintHair  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintCloth = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintFeat  = new Paint(Paint.ANTI_ALIAS_FLAG);

    private String gender = "male";   // "male" | "female"
    private float  phase  = 0f;       // 0..1 looping
    private ValueAnimator idleAnim;

    public ProfileAvatarView(Context context) { super(context); }
    public ProfileAvatarView(Context context, AttributeSet attrs) { super(context, attrs); }

    public void setGender(String g) {
        if (g == null) return;
        this.gender = g.toLowerCase().startsWith("f") ? "female" : "male";
        invalidate();
    }

    private int accent() {
        return "female".equals(gender)
                ? Color.parseColor("#EC4899")   // pink accent
                : Color.parseColor("#3B82F6");  // blue accent
    }

    private int clothColor() {
        return "female".equals(gender)
                ? Color.parseColor("#EC4899")
                : Color.parseColor("#3B82F6");
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        idleAnim = ValueAnimator.ofFloat(0f, 1f);
        idleAnim.setDuration(2600);
        idleAnim.setRepeatCount(ValueAnimator.INFINITE);
        idleAnim.setInterpolator(new LinearInterpolator());
        idleAnim.addUpdateListener(a -> { phase = (float) a.getAnimatedValue(); invalidate(); });
        idleAnim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (idleAnim != null) idleAnim.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f;

        // Idle motion
        float breathe = 1f + (float) Math.sin(phase * Math.PI * 2) * 0.02f;   // subtle scale
        float bob     = (float) Math.sin(phase * Math.PI * 2) * h * 0.012f;    // slow vertical bob

        // Soft pulsing glow disc behind the avatar
        float glowPulse = 0.5f + 0.5f * (float) Math.sin(phase * Math.PI * 2);
        float discR = Math.min(w, h) * 0.46f;
        paintGlow.setStyle(Paint.Style.FILL);
        paintGlow.setColor(accent());
        paintGlow.setAlpha((int) (40 + glowPulse * 40));
        canvas.drawCircle(cx, h * 0.5f + bob, discR + 8f, paintGlow);

        paintDisc.setStyle(Paint.Style.FILL);
        paintDisc.setColor(Color.parseColor("#1AFFFFFF"));
        canvas.drawCircle(cx, h * 0.5f + bob, discR, paintDisc);

        canvas.save();
        canvas.translate(0, bob);
        canvas.scale(breathe, breathe, cx, h * 0.5f);

        float headR   = Math.min(w, h) * 0.16f;
        float headCy  = h * 0.42f;

        // Shoulders / torso in a shirt
        float shTop = headCy + headR * 1.15f;
        float shHalf = headR * 1.7f;
        Path shirt = new Path();
        shirt.moveTo(cx - shHalf * 0.45f, shTop);
        shirt.quadTo(cx - shHalf, shTop, cx - shHalf, shTop + headR * 1.4f);
        shirt.lineTo(cx + shHalf, shTop + headR * 1.4f);
        shirt.quadTo(cx + shHalf, shTop, cx + shHalf * 0.45f, shTop);
        shirt.quadTo(cx, shTop - headR * 0.2f, cx - shHalf * 0.45f, shTop);
        shirt.close();
        paintCloth.setStyle(Paint.Style.FILL);
        paintCloth.setColor(clothColor());
        canvas.drawPath(shirt, paintCloth);

        // Neck
        paintSkin.setStyle(Paint.Style.FILL);
        paintSkin.setColor(SKIN);
        canvas.drawRect(cx - headR * 0.35f, headCy + headR * 0.55f,
                cx + headR * 0.35f, headCy + headR * 1.25f, paintSkin);

        // Female: long hair behind shoulders
        if ("female".equals(gender)) {
            paintHair.setStyle(Paint.Style.FILL);
            paintHair.setColor(HAIR);
            canvas.drawRoundRect(new RectF(cx - headR * 1.05f, headCy - headR * 0.2f,
                    cx - headR * 0.55f, headCy + headR * 1.7f), headR * 0.3f, headR * 0.3f, paintHair);
            canvas.drawRoundRect(new RectF(cx + headR * 0.55f, headCy - headR * 0.2f,
                    cx + headR * 1.05f, headCy + headR * 1.7f), headR * 0.3f, headR * 0.3f, paintHair);
        }

        // Ears
        paintSkin.setColor(SKIN);
        canvas.drawCircle(cx - headR * 0.98f, headCy + headR * 0.06f, headR * 0.16f, paintSkin);
        canvas.drawCircle(cx + headR * 0.98f, headCy + headR * 0.06f, headR * 0.16f, paintSkin);

        // Head
        canvas.drawCircle(cx, headCy, headR, paintSkin);

        // Hair cap
        paintHair.setStyle(Paint.Style.FILL);
        paintHair.setColor(HAIR);
        Path cap = new Path();
        if ("female".equals(gender)) {
            // Fuller cap with side framing
            cap.moveTo(cx - headR * 1.12f, headCy + headR * 0.15f);
            cap.cubicTo(cx - headR * 1.2f, headCy - headR * 0.9f,
                    cx - headR * 0.55f, headCy - headR * 1.3f, cx, headCy - headR * 1.28f);
            cap.cubicTo(cx + headR * 0.55f, headCy - headR * 1.3f,
                    cx + headR * 1.2f, headCy - headR * 0.9f, cx + headR * 1.12f, headCy + headR * 0.15f);
            cap.cubicTo(cx + headR * 0.9f, headCy - headR * 0.25f,
                    cx + headR * 0.5f, headCy - headR * 0.15f, cx, headCy - headR * 0.2f);
            cap.cubicTo(cx - headR * 0.5f, headCy - headR * 0.15f,
                    cx - headR * 0.9f, headCy - headR * 0.25f, cx - headR * 1.12f, headCy + headR * 0.15f);
        } else {
            // Short male cap
            cap.moveTo(cx - headR * 1.0f, headCy - headR * 0.05f);
            cap.cubicTo(cx - headR * 1.05f, headCy - headR * 0.85f,
                    cx - headR * 0.5f, headCy - headR * 1.25f, cx, headCy - headR * 1.22f);
            cap.cubicTo(cx + headR * 0.5f, headCy - headR * 1.25f,
                    cx + headR * 1.05f, headCy - headR * 0.85f, cx + headR * 1.0f, headCy - headR * 0.05f);
            cap.cubicTo(cx + headR * 0.75f, headCy - headR * 0.45f,
                    cx + headR * 0.35f, headCy - headR * 0.35f, cx, headCy - headR * 0.42f);
            cap.cubicTo(cx - headR * 0.35f, headCy - headR * 0.35f,
                    cx - headR * 0.75f, headCy - headR * 0.45f, cx - headR * 1.0f, headCy - headR * 0.05f);
        }
        cap.close();
        canvas.drawPath(cap, paintHair);

        // Eyes
        paintFeat.setStyle(Paint.Style.FILL);
        paintFeat.setColor(LINE);
        canvas.drawCircle(cx - headR * 0.34f, headCy + headR * 0.02f, headR * 0.10f, paintFeat);
        canvas.drawCircle(cx + headR * 0.34f, headCy + headR * 0.02f, headR * 0.10f, paintFeat);
        // Eye highlights
        paintFeat.setColor(Color.WHITE);
        canvas.drawCircle(cx - headR * 0.37f, headCy - headR * 0.02f, headR * 0.03f, paintFeat);
        canvas.drawCircle(cx + headR * 0.31f, headCy - headR * 0.02f, headR * 0.03f, paintFeat);

        // Smile
        paintFeat.setStyle(Paint.Style.STROKE);
        paintFeat.setColor(Color.parseColor("#8B4A3D"));
        paintFeat.setStrokeWidth(headR * 0.06f);
        paintFeat.setStrokeCap(Paint.Cap.ROUND);
        RectF smile = new RectF(cx - headR * 0.32f, headCy + headR * 0.12f,
                cx + headR * 0.32f, headCy + headR * 0.55f);
        canvas.drawArc(smile, 20, 140, false, paintFeat);

        canvas.restore();
    }
}
