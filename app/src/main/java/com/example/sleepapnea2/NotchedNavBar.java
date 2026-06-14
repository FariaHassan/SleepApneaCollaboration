package com.example.sleepapnea2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

public class NotchedNavBar extends View {

    private final Paint barPaint  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint holePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path  barPath   = new Path();

    private int   tabCount     = 4;
    private int   activeIndex  = 0;
    private float animatedPos  = 0f;

    private float notchRadius  = 0f;
    private float cornerRadius = 0f;

    public NotchedNavBar(Context context) {
        super(context); init();
    }
    public NotchedNavBar(Context context, AttributeSet attrs) {
        super(context, attrs); init();
    }
    public NotchedNavBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr); init();
    }

    private void init() {
        // Must turn off hardware acceleration for PorterDuff xfermode to work
        setLayerType(LAYER_TYPE_SOFTWARE, null);

        barPaint.setColor(Color.parseColor("#102A43"));
        barPaint.setStyle(Paint.Style.FILL);

        holePaint.setColor(Color.TRANSPARENT);
        holePaint.setStyle(Paint.Style.FILL);
        holePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        notchRadius  = h * 0.46f;
        cornerRadius = h * 0.5f;
    }

    public void setActiveIndex(int index) {
        if (index == activeIndex && animatedPos == index) {
            activeIndex = index;
            return;
        }
        float from = animatedPos;
        activeIndex = index;
        ValueAnimator anim = ValueAnimator.ofFloat(from, index);
        anim.setDuration(300);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            animatedPos = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        float tabW  = (float) w / tabCount;
        float cx    = tabW * animatedPos + tabW / 2f;
        float cy    = 0f; // notch opens at the top edge

        // 1. Draw the full rounded pill
        barPath.reset();
        barPath.addRoundRect(0, 0, w, h, cornerRadius, cornerRadius, Path.Direction.CW);
        canvas.drawPath(barPath, barPaint);

        // 2. Punch a transparent circle at the top to make the notch
        canvas.drawCircle(cx, cy, notchRadius, holePaint);
    }
}