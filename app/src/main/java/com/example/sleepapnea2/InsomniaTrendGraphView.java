package com.example.sleepapnea2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 7-day trend graph for the insomnia result screen.
 *
 * Same visual language as TrendLineGraphView (neon lines on a faint grid),
 * but plots insomnia metrics with their own scales:
 *   • Sleep hours  → cyan   (range 0–12 h)
 *   • Quality      → green  (range 1–10)
 *   • Stress       → pink   (range 0–10)
 */
public class InsomniaTrendGraphView extends View {

    private Paint paintGrid, paintText;
    private Paint paintSleep, paintQuality, paintStress;

    private List<Float> sleepList   = new ArrayList<>();
    private List<Float> qualityList = new ArrayList<>();
    private List<Float> stressList  = new ArrayList<>();

    private final String[] days = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};

    public InsomniaTrendGraphView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        paintGrid = new Paint();
        paintGrid.setColor(Color.parseColor("#33FFFFFF"));
        paintGrid.setStrokeWidth(2f);
        paintGrid.setStyle(Paint.Style.STROKE);

        paintText = new Paint();
        paintText.setColor(Color.parseColor("#FFFFFF"));
        paintText.setTextSize(28f);
        paintText.setAntiAlias(true);
        paintText.setTextAlign(Paint.Align.CENTER);

        // Sleep hours: Bright Cyan
        paintSleep = new Paint();
        paintSleep.setColor(Color.parseColor("#00E5FF"));
        paintSleep.setStrokeWidth(5f);
        paintSleep.setStyle(Paint.Style.STROKE);
        paintSleep.setAntiAlias(true);

        // Sleep quality: Emerald Green
        paintQuality = new Paint();
        paintQuality.setColor(Color.parseColor("#10B981"));
        paintQuality.setStrokeWidth(5f);
        paintQuality.setStyle(Paint.Style.STROKE);
        paintQuality.setAntiAlias(true);

        // Stress level: Neon Pink
        paintStress = new Paint();
        paintStress.setColor(Color.parseColor("#FF2E93"));
        paintStress.setStrokeWidth(5f);
        paintStress.setStyle(Paint.Style.STROKE);
        paintStress.setAntiAlias(true);
    }

    public void setLiveTrendData(List<Float> sleep, List<Float> quality, List<Float> stress) {
        if (sleep != null)   this.sleepList = sleep;
        if (quality != null) this.qualityList = quality;
        if (stress != null)  this.stressList = stress;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int width = getWidth();
        int height = getHeight();

        float paddingLeft = 60f;
        float paddingRight = 60f;
        float paddingTop = 40f;
        float paddingBottom = 60f;

        float graphWidth = width - paddingLeft - paddingRight;
        float graphHeight = height - paddingTop - paddingBottom;
        float stepX = graphWidth / 6f;

        // Horizontal guide lines
        int horizontalSections = 4;
        for (int j = 0; j <= horizontalSections; j++) {
            float y = paddingTop + (graphHeight / horizontalSections) * j;
            canvas.drawLine(paddingLeft, y, paddingLeft + graphWidth, y, paintGrid);
        }

        // Vertical lines + day labels
        for (int i = 0; i < 7; i++) {
            float x = paddingLeft + (i * stepX);
            canvas.drawLine(x, paddingTop, x, paddingTop + graphHeight, paintGrid);
            canvas.drawText(days[i], x, height - 15f, paintText);
        }

        int dataSize = sleepList.size();
        if (dataSize == 0) return;

        int pointsToDraw = Math.min(dataSize, 7);

        Path pathSleep   = new Path();
        Path pathQuality = new Path();
        Path pathStress  = new Path();

        for (int i = 0; i < pointsToDraw; i++) {
            float x = paddingLeft + (i * stepX);
            int idx = dataSize - pointsToDraw + i;

            float rawSleep   = sleepList.get(idx);
            float rawQuality = idx < qualityList.size() ? qualityList.get(idx) : 5f;
            float rawStress  = idx < stressList.size()  ? stressList.get(idx)  : 5f;

            // Sleep 0–12 h
            float ySleep = paddingTop + graphHeight
                    - (Math.min(Math.max(rawSleep, 0f), 12f) / 12f * graphHeight);
            // Quality 1–10
            float yQuality = paddingTop + graphHeight
                    - ((Math.min(Math.max(rawQuality, 1f), 10f) - 1f) / 9f * graphHeight);
            // Stress 0–10
            float yStress = paddingTop + graphHeight
                    - (Math.min(Math.max(rawStress, 0f), 10f) / 10f * graphHeight);

            if (i == 0) {
                pathSleep.moveTo(x, ySleep);
                pathQuality.moveTo(x, yQuality);
                pathStress.moveTo(x, yStress);
            } else {
                pathSleep.lineTo(x, ySleep);
                pathQuality.lineTo(x, yQuality);
                pathStress.lineTo(x, yStress);
            }

            // Marker dots
            paintSleep.setStyle(Paint.Style.FILL);
            canvas.drawCircle(x, ySleep, 7f, paintSleep);
            paintSleep.setStyle(Paint.Style.STROKE);

            paintQuality.setStyle(Paint.Style.FILL);
            canvas.drawCircle(x, yQuality, 7f, paintQuality);
            paintQuality.setStyle(Paint.Style.STROKE);

            paintStress.setStyle(Paint.Style.FILL);
            canvas.drawCircle(x, yStress, 7f, paintStress);
            paintStress.setStyle(Paint.Style.STROKE);
        }

        canvas.drawPath(pathSleep, paintSleep);
        canvas.drawPath(pathQuality, paintQuality);
        canvas.drawPath(pathStress, paintStress);
    }
}
