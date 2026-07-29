package com.example.sleepapnea2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/**
 * Seven circles — one per logged day — each filled like a glass of water with
 * a live wavy surface. The fill level is that day's sleep divided by the
 * user's sleep goal, so a 4-hour night against an 8-hour goal shows a
 * half-full circle with the wave sloshing across the middle.
 *
 * Two things animate:
 *   1. the water LEVEL rises from empty to its target once, when data is set
 *   2. the wave PHASE loops forever, so the surface keeps moving
 *
 * Days with no logged entry stay empty with a dim ring, which is how the user
 * spots the gaps in their week.
 *
 * Feed it with setWeek(fractions, hasData, labels) — everything else (colour
 * bands, wave shape, sizing) is handled here.
 */
public class SleepGoalWeekView extends View {

    private static final int DAYS = 7;

    /** Where the water should end up, 0..1 (values above 1 are clamped). */
    private final float[] targetFill = new float[DAYS];
    /** Where the water is right now — what actually gets drawn. */
    private final float[] currentFill = new float[DAYS];
    /** False for days the user never logged. */
    private final boolean[] hasData = new boolean[DAYS];
    /** Single letter under each circle. */
    private String[] labels = {"S", "M", "T", "W", "T", "F", "S"};

    private final Paint ringPaint     = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wellPaint     = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wavePaint     = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint waveBackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint    = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint checkPaint    = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path clipPath = new Path();
    private final Path wavePath = new Path();

    /** Loops 0..2π forever and drives the wave motion. */
    private float phase = 0f;
    private ValueAnimator phaseAnim;
    private ValueAnimator levelAnim;

    private static final int COLOR_RING_EMPTY = Color.parseColor("#3A3A55");
    private static final int COLOR_RING       = Color.parseColor("#4C4C6D");
    private static final int COLOR_WELL       = Color.parseColor("#1A1A2E");
    private static final int COLOR_LABEL      = Color.parseColor("#94A3B8");

    public SleepGoalWeekView(Context c) { super(c); init(); }
    public SleepGoalWeekView(Context c, AttributeSet a) { super(c, a); init(); }
    public SleepGoalWeekView(Context c, AttributeSet a, int s) { super(c, a, s); init(); }

    private void init() {
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(dp(2f));

        wellPaint.setStyle(Paint.Style.FILL);
        wellPaint.setColor(COLOR_WELL);

        wavePaint.setStyle(Paint.Style.FILL);
        waveBackPaint.setStyle(Paint.Style.FILL);

        labelPaint.setColor(COLOR_LABEL);
        labelPaint.setTextSize(dp(10f));
        labelPaint.setTextAlign(Paint.Align.CENTER);

        checkPaint.setStyle(Paint.Style.STROKE);
        checkPaint.setStrokeWidth(dp(2f));
        checkPaint.setStrokeCap(Paint.Cap.ROUND);
        checkPaint.setColor(Color.WHITE);

        startPhaseLoop();
    }

    /**
     * @param fractions sleep ÷ goal for each of the last 7 days, oldest first
     * @param logged    false where the user has no entry for that day
     * @param dayLabels one short label per day (e.g. "M", "T"), may be null
     */
    public void setWeek(float[] fractions, boolean[] logged, String[] dayLabels) {
        for (int i = 0; i < DAYS; i++) {
            float f = (fractions != null && i < fractions.length) ? fractions[i] : 0f;
            targetFill[i] = Math.max(0f, Math.min(1f, f));
            hasData[i] = logged != null && i < logged.length && logged[i];
        }
        if (dayLabels != null && dayLabels.length >= DAYS) {
            labels = dayLabels;
        }
        animateLevels();
    }

    /** Raises the water from empty to each day's target once. */
    private void animateLevels() {
        if (levelAnim != null) levelAnim.cancel();
        levelAnim = ValueAnimator.ofFloat(0f, 1f);
        levelAnim.setDuration(1200);
        levelAnim.setInterpolator(new DecelerateInterpolator());
        levelAnim.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            for (int i = 0; i < DAYS; i++) currentFill[i] = targetFill[i] * t;
            invalidate();
        });
        levelAnim.start();
    }

    /** The never-ending part: keeps the surface sloshing. */
    private void startPhaseLoop() {
        if (phaseAnim != null) phaseAnim.cancel();
        phaseAnim = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
        phaseAnim.setDuration(2200);
        phaseAnim.setRepeatCount(ValueAnimator.INFINITE);
        phaseAnim.setInterpolator(new LinearInterpolator());
        phaseAnim.addUpdateListener(a -> {
            phase = (float) a.getAnimatedValue();
            invalidate();
        });
        phaseAnim.start();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        // circle diameter from the available width, plus room for the label
        float gap = dp(6f);
        float d = (w - gap * (DAYS - 1)) / DAYS;
        d = Math.min(d, dp(44f));
        int h = (int) (d + dp(18f));
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float gap = dp(6f);
        float w = getWidth();
        float d = Math.min((w - gap * (DAYS - 1)) / DAYS, dp(44f));
        float r = d / 2f;
        // centre the row if the circles were capped at their max size
        float totalW = d * DAYS + gap * (DAYS - 1);
        float startX = (w - totalW) / 2f;
        float cy = r;

        for (int i = 0; i < DAYS; i++) {
            float cx = startX + i * (d + gap) + r;
            drawDay(canvas, cx, cy, r, i);

            canvas.drawText(labels[i % labels.length], cx, cy + r + dp(13f), labelPaint);
        }
    }

    private void drawDay(Canvas canvas, float cx, float cy, float r, int index) {
        float fill = currentFill[index];
        boolean logged = hasData[index];

        // the dark well behind the water
        canvas.drawCircle(cx, cy, r - dp(1f), wellPaint);

        if (logged && fill > 0.01f) {
            int color = colorFor(targetFill[index]);

            clipPath.reset();
            clipPath.addCircle(cx, cy, r - dp(1.5f), Path.Direction.CW);

            int save = canvas.save();
            canvas.clipPath(clipPath);

            // Amplitude fades out at both extremes: a full or empty circle
            // shouldn't have a wave sticking out of it.
            float amp = dp(3.2f) * (float) Math.sin(Math.PI * Math.min(1f, Math.max(0f, fill)));
            float level = cy + r - (fill * 2f * r);

            // back wave — same colour, dimmer, offset half a cycle for depth
            waveBackPaint.setColor(color);
            waveBackPaint.setAlpha(90);
            buildWave(cx, cy, r, level, amp * 0.7f, phase + (float) Math.PI * 0.8f, 1.3f);
            canvas.drawPath(wavePath, waveBackPaint);

            // front wave
            wavePaint.setColor(color);
            wavePaint.setAlpha(220);
            buildWave(cx, cy, r, level, amp, phase, 1f);
            canvas.drawPath(wavePath, wavePaint);

            canvas.restoreToCount(save);

            // goal reached — a small tick sits on top of the full circle
            if (targetFill[index] >= 0.999f) {
                float s = r * 0.42f;
                canvas.drawLine(cx - s * 0.7f, cy, cx - s * 0.1f, cy + s * 0.55f, checkPaint);
                canvas.drawLine(cx - s * 0.1f, cy + s * 0.55f, cx + s * 0.8f, cy - s * 0.6f, checkPaint);
            }
        }

        ringPaint.setColor(logged ? COLOR_RING : COLOR_RING_EMPTY);
        canvas.drawCircle(cx, cy, r - dp(1f), ringPaint);
    }

    /** Builds one sine surface plus the body of water below it. */
    private void buildWave(float cx, float cy, float r, float level,
                           float amp, float ph, float freqScale) {
        float left = cx - r;
        float right = cx + r;
        float bottom = cy + r;
        float waveLen = (2f * r) / freqScale;

        wavePath.reset();
        wavePath.moveTo(left, level);
        for (float x = left; x <= right; x += 2f) {
            float y = level + amp * (float) Math.sin((2 * Math.PI * (x - left) / waveLen) + ph);
            wavePath.lineTo(x, y);
        }
        wavePath.lineTo(right, bottom);
        wavePath.lineTo(left, bottom);
        wavePath.close();
    }

    /** Colour band by how close that night got to the goal. */
    private int colorFor(float f) {
        if (f >= 0.999f) return Color.parseColor("#10B981");  // goal reached
        if (f >= 0.75f)  return Color.parseColor("#00E5FF");  // close
        if (f >= 0.5f)   return Color.parseColor("#ffbf65");  // half way
        return Color.parseColor("#ff5768");                   // well short
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDetachedFromWindow() {
        if (phaseAnim != null) phaseAnim.cancel();
        if (levelAnim != null) levelAnim.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startPhaseLoop();
    }
}
