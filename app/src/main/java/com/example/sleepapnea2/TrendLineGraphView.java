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

public class TrendLineGraphView extends View {

    private Paint paintGrid, paintText;
    private Paint paintSleep, paintSteps, paintHeart;

    private List<Float> sleepList = new ArrayList<>();
    private List<Float> stepsList = new ArrayList<>();
    private List<Float> heartList = new ArrayList<>();

    private final String[] days = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};

    public TrendLineGraphView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        // গ্রিড লাইন: হালকা অপাসিটি হোয়াইট, যাতে ট্রান্সপারেন্ট ব্যাকগ্রাউন্ডে নিওন লাইন সুন্দর ফোটে
        paintGrid = new Paint();
        paintGrid.setColor(Color.parseColor("#33FFFFFF"));
        paintGrid.setStrokeWidth(2f);
        paintGrid.setStyle(Paint.Style.STROKE);

        paintText = new Paint();
        paintText.setColor(Color.parseColor("#FFFFFF"));
        paintText.setTextSize(28f);
        paintText.setAntiAlias(true);
        paintText.setTextAlign(Paint.Align.CENTER);

        // Sleep Line: Bright Cyan
        paintSleep = new Paint();
        paintSleep.setColor(Color.parseColor("#00E5FF"));
        paintSleep.setStrokeWidth(5f);
        paintSleep.setStyle(Paint.Style.STROKE);
        paintSleep.setAntiAlias(true);

        // Steps Line: Emerald Green
        paintSteps = new Paint();
        paintSteps.setColor(Color.parseColor("#10B981"));
        paintSteps.setStrokeWidth(5f);
        paintSteps.setStyle(Paint.Style.STROKE);
        paintSteps.setAntiAlias(true);

        // Heart Rate Line: Neon Pink
        paintHeart = new Paint();
        paintHeart.setColor(Color.parseColor("#FF2E93"));
        paintHeart.setStrokeWidth(5f);
        paintHeart.setStyle(Paint.Style.STROKE);
        paintHeart.setAntiAlias(true);
    }

    public void setLiveTrendData(List<Float> sleep, List<Float> steps, List<Float> heart) {
        if (sleep != null) this.sleepList = sleep;
        if (steps != null) this.stepsList = steps;
        if (heart != null) this.heartList = heart;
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

        // --- ১. অনুভূমিক (Horizontal Grid Lines) ড্রয়িং ---
        // গ্রাফ এরিয়াকে সমান্তরাল ৪টি ভাগে ভাগ করে হরিজন্টাল গাইডলাইন টানা হয়েছে
        int horizontalSections = 4;
        for (int j = 0; j <= horizontalSections; j++) {
            float y = paddingTop + (graphHeight / horizontalSections) * j;
            canvas.drawLine(paddingLeft, y, paddingLeft + graphWidth, y, paintGrid);
        }

        // --- ২. উলম্ব (Vertical Grid Lines) এবং দিনের নাম ড্রয়িং ---
        for (int i = 0; i < 7; i++) {
            float x = paddingLeft + (i * stepX);
            canvas.drawLine(x, paddingTop, x, paddingTop + graphHeight, paintGrid);
            canvas.drawText(days[i], x, height - 15f, paintText);
        }

        int dataSize = sleepList.size();
        if (dataSize == 0) return;

        int pointsToDraw = Math.min(dataSize, 7);

        Path pathSleep = new Path();
        Path pathSteps = new Path();
        Path pathHeart = new Path();

        for (int i = 0; i < pointsToDraw; i++) {
            float x = paddingLeft + (i * stepX);

            float rawSleep = sleepList.get(dataSize - pointsToDraw + i);
            float rawSteps = stepsList.get(dataSize - pointsToDraw + i);
            float rawHeart = heartList.get(dataSize - pointsToDraw + i);

            float ySleep = paddingTop + graphHeight - ((Math.min(Math.max(rawSleep, 4f), 10f) - 4f) / 6f * graphHeight);
            float ySteps = paddingTop + graphHeight - ((Math.min(Math.max(rawSteps, 2000f), 12000f) - 2000f) / 10000f * graphHeight);
            float yHeart = paddingTop + graphHeight - ((Math.min(Math.max(rawHeart, 50f), 100f) - 50f) / 50f * graphHeight);

            if (i == 0) {
                pathSleep.moveTo(x, ySleep);
                pathSteps.moveTo(x, ySteps);
                pathHeart.moveTo(x, yHeart);
            } else {
                pathSleep.lineTo(x, ySleep);
                pathSteps.lineTo(x, ySteps);
                pathHeart.lineTo(x, yHeart);
            }

            // মার্কার ডট ড্র করা
            paintSleep.setStyle(Paint.Style.FILL);
            canvas.drawCircle(x, ySleep, 7f, paintSleep);
            paintSleep.setStyle(Paint.Style.STROKE);

            paintSteps.setStyle(Paint.Style.FILL);
            canvas.drawCircle(x, ySteps, 7f, paintSteps);
            paintSteps.setStyle(Paint.Style.STROKE);

            paintHeart.setStyle(Paint.Style.FILL);
            canvas.drawCircle(x, yHeart, 7f, paintHeart);
            paintHeart.setStyle(Paint.Style.STROKE);
        }

        // ফাইনাল লাইন ড্র করা
        canvas.drawPath(pathSleep, paintSleep);
        canvas.drawPath(pathSteps, paintSteps);
        canvas.drawPath(pathHeart, paintHeart);
    }
}