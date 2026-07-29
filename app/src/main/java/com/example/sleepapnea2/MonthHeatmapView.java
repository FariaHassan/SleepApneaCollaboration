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
 * Five weeks of nights as a grid of small rounded squares, GitHub-style.
 *
 * The wavy circles show one week in detail; this shows the shape of a whole
 * month at a glance — where the good runs were and where the gaps are.
 *
 * Rows are weeks (oldest at the top), columns are weekdays, so a column that
 * is consistently dark tells the user something a weekly view never could:
 * that, say, every Friday is bad.
 *
 * Feed it with setMonth(fractions, logged, weekdayOffset).
 */
public class MonthHeatmapView extends View {

    public static final int WEEKS = 5;
    public static final int COLS = 7;
    public static final int CELLS = WEEKS * COLS;

    private final float[] fractions = new float[CELLS];
    private final boolean[] logged = new boolean[CELLS];

    private final Paint cellPaint  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint todayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private static final String[] DAY_LETTERS = {"S", "M", "T", "W", "T", "F", "S"};

    /** Which cell is today — gets a highlight ring. -1 for none. */
    private int todayIndex = -1;
    /** Fade-in so the grid doesn't just pop into place. */
    private float reveal = 1f;
    private ValueAnimator revealAnim;

    public MonthHeatmapView(Context c) { super(c); init(); }
    public MonthHeatmapView(Context c, AttributeSet a) { super(c, a); init(); }
    public MonthHeatmapView(Context c, AttributeSet a, int s) { super(c, a, s); init(); }

    private void init() {
        cellPaint.setStyle(Paint.Style.FILL);

        emptyPaint.setStyle(Paint.Style.FILL);
        emptyPaint.setColor(Color.parseColor("#241F45"));

        labelPaint.setColor(Color.parseColor("#7E76B0"));
        labelPaint.setTextSize(dp(9f));
        labelPaint.setTextAlign(Paint.Align.CENTER);

        todayPaint.setStyle(Paint.Style.STROKE);
        todayPaint.setStrokeWidth(dp(1.5f));
        todayPaint.setColor(Color.parseColor("#FFFFFF"));
    }

    /**
     * @param frac      sleep ÷ goal per day, oldest first, length CELLS
     * @param has       false for days with no entry
     * @param todayCell index of today in the grid, or -1
     */
    public void setMonth(float[] frac, boolean[] has, int todayCell) {
        for (int i = 0; i < CELLS; i++) {
            fractions[i] = (frac != null && i < frac.length) ? Math.max(0f, Math.min(1f, frac[i])) : 0f;
            logged[i] = has != null && i < has.length && has[i];
        }
        todayIndex = todayCell;

        if (revealAnim != null) revealAnim.cancel();
        revealAnim = ValueAnimator.ofFloat(0f, 1f);
        revealAnim.setDuration(700);
        revealAnim.setInterpolator(new DecelerateInterpolator());
        revealAnim.addUpdateListener(a -> {
            reveal = (float) a.getAnimatedValue();
            invalidate();
        });
        revealAnim.start();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        float gap = dp(4f);
        float cell = (w - gap * (COLS - 1)) / COLS;
        cell = Math.min(cell, dp(30f));
        int h = (int) (dp(14f) + WEEKS * cell + (WEEKS - 1) * gap);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float gap = dp(4f);
        float w = getWidth();
        float cell = Math.min((w - gap * (COLS - 1)) / COLS, dp(30f));
        float gridW = cell * COLS + gap * (COLS - 1);
        float startX = (w - gridW) / 2f;
        float top = dp(14f);
        float radius = dp(4f);

        // weekday letters across the top
        for (int c = 0; c < COLS; c++) {
            float cx = startX + c * (cell + gap) + cell / 2f;
            canvas.drawText(DAY_LETTERS[c], cx, dp(9f), labelPaint);
        }

        for (int i = 0; i < CELLS; i++) {
            int row = i / COLS;
            int col = i % COLS;
            float left = startX + col * (cell + gap);
            float t = top + row * (cell + gap);
            rect.set(left, t, left + cell, t + cell);

            if (!logged[i]) {
                canvas.drawRoundRect(rect, radius, radius, emptyPaint);
            } else {
                cellPaint.setColor(colorFor(fractions[i]));
                // cells fade in together rather than one by one — subtler
                cellPaint.setAlpha((int) (255 * reveal));
                canvas.drawRoundRect(rect, radius, radius, cellPaint);
            }

            if (i == todayIndex) {
                canvas.drawRoundRect(rect, radius, radius, todayPaint);
            }
        }
    }

    /** Same colour language as the weekly circles, so the two agree. */
    private int colorFor(float f) {
        if (f >= 0.999f) return Color.parseColor("#10B981");
        if (f >= 0.75f)  return Color.parseColor("#00E5FF");
        if (f >= 0.5f)   return Color.parseColor("#ffbf65");
        return Color.parseColor("#ff5768");
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDetachedFromWindow() {
        if (revealAnim != null) revealAnim.cancel();
        super.onDetachedFromWindow();
    }
}
