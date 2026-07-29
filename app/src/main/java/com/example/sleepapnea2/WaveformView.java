package com.example.sleepapnea2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

public class WaveformView extends View {

    private int[] bars;
    private int   progressPercent = 0;

    private final Paint playedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unplayedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public WaveformView(Context context) { super(context); init(); }
    public WaveformView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        playedPaint.setColor(android.graphics.Color.parseColor("#7796CB"));
        unplayedPaint.setColor(android.graphics.Color.parseColor("#2AFFFFFF"));
    }

    // Call this to set bars and starting progress
    public void setBars(int[] bars, int progressPercent) {
        this.bars = bars;
        this.progressPercent = progressPercent;
        postInvalidate(); // Safe for both Main and Background threads
    }

    // Call this when seek bar moves
    public void setProgress(int progressPercent) {
        this.progressPercent = progressPercent;
        postInvalidate(); // Safe for both Main and Background threads
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bars == null || bars.length == 0) return;

        int w      = getWidth();
        int h      = getHeight();
        int count  = bars.length;
        float gap  = 2f;
        float barW = (w - gap * (count - 1)) / count;
        float cx   = (progressPercent / 100f) * w; // pixel position of playhead

        for (int i = 0; i < count; i++) {
            float left  = i * (barW + gap);
            float barH  = (bars[i] / 52f) * h; // 52 = max bar value
            float top   = h - barH;
            float right = left + barW;

            Paint p = (left < cx) ? playedPaint : unplayedPaint;

            // Opacity boost for played section based on bar height
            if (left < cx) {
                float alpha = 0.55f + (bars[i] / 52f) * 0.45f;
                p.setAlpha((int)(alpha * 255));
            } else {
                p.setAlpha(180);
            }

            RectF rect = new RectF(left, top, right, (float) h);
            canvas.drawRoundRect(rect, 3, 3, p);
        }
    }
}