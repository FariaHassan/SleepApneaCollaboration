package com.example.sleepapnea2;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.*;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;

import java.text.SimpleDateFormat;
import java.util.*;

public class SnoringActivity extends AppCompatActivity {

    private static final String TAG = "SnoringActivity";
    private static final float MAX_CLIP_DURATION_SEC = 7.0f;
    private static final SimpleDateFormat HHMM_FORMAT = new SimpleDateFormat("HH:mm", Locale.getDefault());

    // Risk color thresholds, exactly as specified: 0-39 green, 40-59 orange, 60-100 red.
    private static final int RISK_GREEN_MAX = 39;
    private static final int RISK_ORANGE_MAX = 59;
    private static final int COLOR_GREEN = Color.parseColor("#66BB6A");
    private static final int COLOR_ORANGE = Color.parseColor("#FFCC66");
    private static final int COLOR_RED = Color.parseColor("#FF6B6B");

    private SnoringViewModel viewModel;
    private TextView tvEpisodes, tvDuration, tvIntensity, tvFrequency;
    private TextView tvRiskLevel, tvRiskScore;
    private android.view.View riskBanner;
    private PieChart riskRingChart;
    private RecyclerView timelineRecycler;
    private TextView tvTimelineEmpty;
    private SnoringTimelineAdapter timelineAdapter;
    private BarChart barChart;
    private TextView tvYesterdayHigh, tvYesterdayMid, tvTodayHigh, tvTodayMid;
    private TextView tvYesterdayLabel, tvTodayLabel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_snoring);

        bindViews();
        setupTimeline();
        setupViewModel();
        checkAndRunAnalysis();
    }

    private void bindViews() {
        tvEpisodes = findViewById(R.id.tvEpisodes);
        tvDuration = findViewById(R.id.tvDuration);
        tvIntensity = findViewById(R.id.tvIntensity);
        tvFrequency = findViewById(R.id.tvFrequency);
        tvRiskLevel = findViewById(R.id.tvRiskLevel);
        tvRiskScore = findViewById(R.id.tvRiskScore);
        riskBanner = findViewById(R.id.riskBanner);
        riskRingChart = findViewById(R.id.riskRingChart);
        timelineRecycler = findViewById(R.id.timelineRecycler);
        tvTimelineEmpty = findViewById(R.id.tvTimelineEmpty);
        barChart = findViewById(R.id.barChart);

        tvYesterdayLabel = findViewById(R.id.tvYesterdayLabel);
        tvTodayLabel = findViewById(R.id.tvTodayLabel);
        tvYesterdayHigh = findViewById(R.id.tvYesterdayHigh);
        tvYesterdayMid = findViewById(R.id.tvYesterdayMid);
        tvTodayHigh = findViewById(R.id.tvTodayHigh);
        tvTodayMid = findViewById(R.id.tvTodayMid);
    }

    private void setupTimeline() {
        timelineAdapter = new SnoringTimelineAdapter(this::openPlayerFor);
        timelineRecycler.setLayoutManager(new LinearLayoutManager(this));
        timelineRecycler.setAdapter(timelineAdapter);
    }

    private void setupViewModel() {
        viewModel = new ViewModelProvider(this).get(SnoringViewModel.class);

        // Top-3-by-intensity episodes -> RecyclerView. This LiveData comes straight
        // from Room, so the instant analyseRecording() finishes inserting rows, this
        // observer fires and the list updates itself -- no manual refresh anywhere.
        viewModel.todayEpisodes.observe(this, episodes -> {
            boolean empty = episodes == null || episodes.isEmpty();
            tvTimelineEmpty.setVisibility(empty ? android.view.View.VISIBLE : android.view.View.GONE);
            timelineRecycler.setVisibility(empty ? android.view.View.GONE : android.view.View.VISIBLE);
            timelineAdapter.submitList(episodes);
        });

        viewModel.todaySummary.observe(this, summary -> {
            if (summary != null) populateDashboard(summary);
        });

        viewModel.last7Days.observe(this, summaries -> {
            List<DailySummary> full7Days = viewModel.getPadded7Days(summaries);
            populateBarChart(full7Days);

            if (summaries != null && !summaries.isEmpty()) {
                SnoringViewModel.ComparisonResult cmp = viewModel.buildComparison(summaries);
                populateComparison(cmp);
            }
        });

        viewModel.getErrorMessage().observe(this, msg -> {
            if (msg != null) {
                android.widget.Toast.makeText(this, "Analysis failed: " + msg, android.widget.Toast.LENGTH_LONG).show();
            }
        });
    }

    private void openPlayerFor(SnoringEpisode ep) {
        float displayDuration = Math.min(ep.durationSec, MAX_CLIP_DURATION_SEC);

        SnoringPlayerSheet.newInstance(
                HHMM_FORMAT.format(new Date(ep.startTimeMs)),
                formatDuration((long) (displayDuration * 1000)),
                String.format(Locale.getDefault(), "%.0f dB avg", ep.avgAmplitude),
                ep.intensity,
                ep.audioFilePath
        ).show(getSupportFragmentManager(), "player");
    }

    private void populateDashboard(DailySummary summary) {
        tvEpisodes.setText(String.valueOf(summary.totalEpisodes));
        tvDuration.setText(summary.totalSnoringDurationSec < 60
                ? (int) summary.totalSnoringDurationSec + "s"
                : (int) (summary.totalSnoringDurationSec / 60) + "m");

        String dominant = (summary.highEpisodes >= summary.mediumEpisodes && summary.highEpisodes >= summary.lowEpisodes)
                ? "High" : (summary.mediumEpisodes >= summary.lowEpisodes) ? "Med" : "Low";
        tvIntensity.setText(dominant);

        tvFrequency.setText(String.format(Locale.getDefault(), "%.1f / hr", summary.frequencyPerHour));

        // Use the risk score computed once at analysis time (SnoringRepository#computeRiskScore),
        // not a re-derived value with different thresholds -- keeps the dashboard and the
        // 7-day history consistent.
        int riskScore = summary.riskScore;
        tvRiskScore.setText("Est. Score: " + riskScore + " / 100");

        String label;
        int color;
        if (riskScore <= RISK_GREEN_MAX) {
            label = "Low Risk";
            color = COLOR_GREEN;
        } else if (riskScore <= RISK_ORANGE_MAX) {
            label = "Moderate Risk";
            color = COLOR_ORANGE;
        } else {
            label = "High Risk";
            color = COLOR_RED;
        }
        tvRiskLevel.setText(label);
        tvRiskLevel.setTextColor(color);

        // Recolor the whole banner background (rounded-rect drawable) via tinting, so no
        // extra per-state drawable resources are needed.
        if (riskBanner != null && riskBanner.getBackground() != null) {
            Drawable bg = riskBanner.getBackground().mutate();
            DrawableCompat.setTint(bg, applyAlpha(color, 0x33));
            riskBanner.setBackground(bg);
        }

        updateRiskRing(riskScore, color);
    }

    private static int applyAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private void updateRiskRing(int score, int color) {
        riskRingChart.setCenterText(score + "%");
        List<PieEntry> entries = new ArrayList<>(Arrays.asList(new PieEntry(score), new PieEntry(100 - score)));
        PieDataSet ds = new PieDataSet(entries, "");
        ds.setColors(color, applyAlpha(color, 0x33));
        ds.setDrawValues(false);
        riskRingChart.setData(new PieData(ds));
        riskRingChart.invalidate();
    }

    private void populateBarChart(List<DailySummary> trackedDays) {
        if (trackedDays == null || trackedDays.isEmpty()) return;

        ArrayList<BarEntry> entries = new ArrayList<>();
        ArrayList<String> dayLabels = new ArrayList<>();

        SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        SimpleDateFormat outputFormat = new SimpleDateFormat("EEE", Locale.getDefault());

        for (int i = 0; i < trackedDays.size(); i++) {
            DailySummary s = trackedDays.get(i);
            entries.add(new BarEntry(i, s.totalEpisodes));

            try {
                Date date = inputFormat.parse(s.date);
                if (date != null) dayLabels.add(outputFormat.format(date));
            } catch (Exception e) {
                dayLabels.add("?");
            }
        }

        float maxEpisodes = 0;
        for (DailySummary s : trackedDays) {
            if (s.totalEpisodes > maxEpisodes) maxEpisodes = s.totalEpisodes;
        }

        barChart.getAxisLeft().setAxisMinimum(0f);
        barChart.getAxisLeft().setTextColor(Color.WHITE);
        barChart.getAxisRight().setTextColor(Color.WHITE);
        barChart.getAxisRight().setEnabled(false);

        if (maxEpisodes <= 20) {
            barChart.getAxisLeft().setAxisMaximum(20f);
            barChart.getAxisLeft().setLabelCount(5, true);
        } else {
            barChart.getAxisLeft().resetAxisMaximum();
            barChart.getAxisLeft().setLabelCount(6, false);
        }

        barChart.getAxisLeft().setGranularity(1f);
        BarDataSet dataSet = new BarDataSet(entries, "Episodes");
        dataSet.setColor(Color.parseColor("#7796CB"));
        dataSet.setDrawValues(false);

        BarData data = new BarData(dataSet);
        barChart.setData(data);

        XAxis xAxis = barChart.getXAxis();
        xAxis.setValueFormatter(new IndexAxisValueFormatter(dayLabels));
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setTextColor(Color.WHITE);
        xAxis.setDrawGridLines(false);
        xAxis.setGranularity(1f);

        barChart.getDescription().setEnabled(false);
        barChart.getLegend().setEnabled(false);
        barChart.invalidate();
    }

    private void populateComparison(SnoringViewModel.ComparisonResult cmp) {
        if (cmp == null) return;

        tvTodayLabel.setText(cmp.todayDateStr != null ? cmp.todayDateStr.toUpperCase() : "LATEST");

        if ("N/A".equals(cmp.yesterdayDateStr)) {
            tvYesterdayLabel.setText("PREVIOUS");
        } else {
            tvYesterdayLabel.setText(cmp.yesterdayDateStr.toUpperCase());
        }

        tvTodayHigh.setText(cmp.todayHigh + " High Episodes");
        tvTodayMid.setText(cmp.todayMedium + " Mid Episodes");

        tvYesterdayHigh.setText(cmp.yesterdayHigh + " High Episodes");
        tvYesterdayMid.setText(cmp.yesterdayMedium + " Mid Episodes");
    }

    private void checkAndRunAnalysis() {
        SharedPreferences prefs = getSharedPreferences("SleepPrefs", MODE_PRIVATE);
        boolean ready = prefs.getBoolean("recording_ready", false);
        String path = prefs.getString("last_wav_path", null);

        if (ready && path != null && new java.io.File(path).exists()) {
            startAnalysis(path, prefs.getLong("recording_start_ms", 0), prefs.getFloat("sleep_duration_sec", 0));
            prefs.edit().putBoolean("recording_ready", false).apply();
        }
    }

    public void startAnalysis(String path, long start, float dur) {
        viewModel.analyseRecording(path, start, dur);
    }

    private String formatDuration(long ms) {
        return (ms / 60000) + " min " + ((ms / 1000) % 60) + " sec";
    }
}
