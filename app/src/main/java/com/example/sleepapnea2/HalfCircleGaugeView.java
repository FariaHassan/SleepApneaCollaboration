package com.example.sleepapnea2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

public class HalfCircleGaugeView extends View {

    private Paint bgPaint;
    private Paint progressPaint;
    private RectF rectF;
    private float progress = 0f; // ০ থেকে ১০০ এর মধ্যে থাকবে

    public HalfCircleGaugeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        // ব্যাকগ্রাউন্ড ট্র্যাকের পেন্টিং লজিক (ধূসর লাইন)
        bgPaint = new Paint();
        bgPaint.setColor(Color.parseColor("#222235"));
        bgPaint.setStyle(Paint.Style.STROKE);
        bgPaint.setStrokeWidth(30f); // লাইনের পুরুত্ব
        bgPaint.setStrokeCap(Paint.Cap.ROUND); // কোনাগুলো গোল হবে
        bgPaint.setAntiAlias(true);

        // প্রোগ্রেস লাইনের পেন্টিং লজিক (নীল লাইন)
        progressPaint = new Paint();
        progressPaint.setColor(Color.parseColor("#3B82F6")); // তোমার পছন্দের ব্লু কালার
        progressPaint.setStyle(Paint.Style.STROKE);
        progressPaint.setStrokeWidth(30f);
        progressPaint.setStrokeCap(Paint.Cap.ROUND);
        progressPaint.setAntiAlias(true);

        rectF = new RectF();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float width = getWidth();
        float height = getHeight();
        float padding = 40f;

        // একটি পারফেক্ট বাউন্ডারি সেট করা যাতে হাফ সার্কেল চ্যাপ্টা না হয়
        rectF.set(padding, padding, width - padding, (height * 2) - padding);

        // ১৮০ ডিগ্রি কোণ থেকে শুরু করে ১৮০ ডিগ্রি পর্যন্ত একটা অর্ধবৃত্ত আঁকা (ব্যাকগ্রাউন্ড)
        canvas.drawArc(rectF, 180, 180, false, bgPaint);

        // কারেন্ট স্কোরের ওপর ভিত্তি করে প্রোগ্রেস আর্ক আঁকা
        float sweepAngle = (progress / 100f) * 180f;
        canvas.drawArc(rectF, 180, sweepAngle, false, progressPaint);
    }

    // জাভা কোড থেকে প্রোগ্রেস সেট করার মেথড
    public void setProgress(float progress) {
        this.progress = Math.max(0f, Math.min(100f, progress));
        invalidate(); // ভিউটি রিফ্রেশ করে আবার ড্র করবে
    }
}