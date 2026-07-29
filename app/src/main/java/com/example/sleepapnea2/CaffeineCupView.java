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
import android.view.animation.OvershootInterpolator;

/**
 * Draws a row of coffee mug icons that fill in (turn brown + get steam)
 * one by one as the caffeine amount (mg) increases. Each mug represents
 * MG_PER_CUP milligrams. Call setMg(int) whenever the caffeine slider
 * value changes.
 */
public class CaffeineCupView extends View {

    private static final int MAX_CUPS   = 5;
    private static final int MG_PER_CUP = 80;

    private final Paint paintOutline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintFill    = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintSteam   = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int   mg             = 0;
    private float filledFraction = 0f; // animated 0..MAX_CUPS
    private final float[] cupScale = new float[MAX_CUPS];

    private ValueAnimator fillAnim;

    public CaffeineCupView(Context context) { super(context); init(); }
    public CaffeineCupView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        for (int i = 0; i < MAX_CUPS; i++) cupScale[i] = 1f;
        paintOutline.setStyle(Paint.Style.STROKE);
        paintOutline.setStrokeWidth(4f);
        paintFill.setStyle(Paint.Style.FILL);
        paintFill.setColor(Color.parseColor("#8B4A2B"));
        paintSteam.setStyle(Paint.Style.STROKE);
        paintSteam.setStrokeWidth(3f);
        paintSteam.setStrokeCap(Paint.Cap.ROUND);
        paintSteam.setColor(Color.parseColor("#C79A6B"));
    }

    /** Call this whenever the caffeine (mg) slider changes. */
    public void setMg(int newMg) {
        int oldFilled = filledCups(mg);
        this.mg = Math.max(0, newMg);
        int newFilled = filledCups(mg);

        if (fillAnim != null) fillAnim.cancel();
        fillAnim = ValueAnimator.ofFloat(filledFraction, newFilled);
        fillAnim.setDuration(240);
        fillAnim.addUpdateListener(a -> { filledFraction = (float) a.getAnimatedValue(); invalidate(); });
        fillAnim.start();

        if (newFilled > oldFilled) {
            for (int i = oldFilled; i < newFilled; i++) popCup(i);
        } else if (newFilled < oldFilled) {
            for (int i = newFilled; i < oldFilled; i++) cupScale[i] = 1f;
        }
    }

    private void popCup(int index) {
        ValueAnimator pop = ValueAnimator.ofFloat(0.4f, 1.15f, 1f);
        pop.setDuration(320);
        pop.setInterpolator(new OvershootInterpolator(2f));
        pop.addUpdateListener(a -> { cupScale[index] = (float) a.getAnimatedValue(); invalidate(); });
        pop.start();
    }

    private int filledCups(int mgValue) {
        return Math.min(MAX_CUPS, Math.round(mgValue / (float) MG_PER_CUP));
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (fillAnim != null) fillAnim.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float gap = w * 0.05f;
        float cupW = (w - gap * (MAX_CUPS - 1)) / MAX_CUPS;
        float cupH = h * 0.72f;
        float top = h * 0.18f;

        int roundedFilled = Math.round(filledFraction);
        for (int i = 0; i < MAX_CUPS; i++) {
            float cx = i * (cupW + gap) + cupW / 2f;
            boolean filled = i < roundedFilled;
            canvas.save();
            canvas.scale(cupScale[i], cupScale[i], cx, top + cupH / 2f);
            drawCup(canvas, cx, top, cupW, cupH, filled);
            canvas.restore();
        }
    }

    private void drawCup(Canvas canvas, float cx, float top, float cupW, float cupH, boolean filled) {
        float bodyW = cupW * 0.68f;
        float bodyH = cupH * 0.80f;
        RectF body = new RectF(cx - bodyW / 2f, top + cupH * 0.20f, cx + bodyW / 2f, top + cupH * 0.20f + bodyH);

        paintOutline.setColor(filled ? Color.parseColor("#5C3620") : Color.parseColor("#C9C3BA"));
        if (filled) {
            canvas.drawRoundRect(body, 8f, 8f, paintFill);
        }
        canvas.drawRoundRect(body, 8f, 8f, paintOutline);

        // Handle
        RectF handle = new RectF(body.right - bodyW * 0.05f, body.top + bodyH * 0.20f,
                body.right + bodyW * 0.40f, body.top + bodyH * 0.70f);
        canvas.drawArc(handle, -90, 180, false, paintOutline);

        // Saucer
        canvas.drawLine(body.left - bodyW * 0.10f, body.bottom + 4f,
                body.right + bodyW * 0.10f, body.bottom + 4f, paintOutline);

        // Steam - only when the cup is filled
        if (filled) {
            float steamY = top + cupH * 0.14f;
            Path steamL = new Path();
            steamL.moveTo(cx - bodyW * 0.16f, steamY);
            steamL.cubicTo(cx - bodyW * 0.28f, steamY - cupH * 0.10f,
                    cx - bodyW * 0.04f, steamY - cupH * 0.16f,
                    cx - bodyW * 0.16f, steamY - cupH * 0.24f);
            canvas.drawPath(steamL, paintSteam);

            Path steamR = new Path();
            steamR.moveTo(cx + bodyW * 0.16f, steamY);
            steamR.cubicTo(cx + bodyW * 0.28f, steamY - cupH * 0.10f,
                    cx + bodyW * 0.04f, steamY - cupH * 0.16f,
                    cx + bodyW * 0.16f, steamY - cupH * 0.24f);
            canvas.drawPath(steamR, paintSteam);
        }
    }
}