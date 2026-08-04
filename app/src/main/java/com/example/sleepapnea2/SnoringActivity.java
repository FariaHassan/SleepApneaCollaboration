package com.example.sleepapnea2;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.*;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;

import java.text.SimpleDateFormat;
import java.util.*;

public class SnoringActivity extends AppCompatActivity {

    private static final String TAG = "SnoringActivity";
    private static final int MAX_TIMELINE_ROWS = 3;
    private static final float MAX_CLIP_DURATION_SEC = 7.0f;
    private static final SimpleDateFormat HHMM_FORMAT = new SimpleDateFormat("HH:mm", Locale.getDefault());

    private SnoringViewModel viewModel;
    private TextView tvEpisodes, tvDuration, tvIntensity, tvFrequency;
    private TextView tvRiskLevel, tvRiskScore;
    private PieChart riskRingChart;
    private LinearLayout timelineContainer;
    private BarChart barChart;
    private TextView tvYesterdayHigh, tvYesterdayMid, tvTodayHigh, tvTodayMid;

    // NEW: Labels for dynamic date comparison
    private TextView tvYesterdayLabel, tvTodayLabel;

    private List<SnoringEpisode> currentEpisodes = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_snoring);

        bindViews();

        checkAndRunAnalysis();
        setupViewModel();
    }

    private void bindViews() {
        tvEpisodes = findViewById(R.id.tvEpisodes);
        tvDuration = findViewById(R.id.tvDuration);
        tvIntensity = findViewById(R.id.tvIntensity);
        tvFrequency = findViewById(R.id.tvFrequency);
        tvRiskLevel = findViewById(R.id.tvRiskLevel);
        tvRiskScore = findViewById(R.id.tvRiskScore);
        riskRingChart = findViewById(R.id.riskRingChart);
        timelineContainer = findViewById(R.id.timelineContainer);
        barChart = findViewById(R.id.barChart);

        tvYesterdayLabel = findViewById(R.id.tvYesterdayLabel);
        tvTodayLabel = findViewById(R.id.tvTodayLabel);

        // ADD THESE INITIALIZATIONS
        tvYesterdayHigh = findViewById(R.id.tvYesterdayHigh);
        tvYesterdayMid = findViewById(R.id.tvYesterdayMid);
        tvTodayHigh = findViewById(R.id.tvTodayHigh);
        tvTodayMid = findViewById(R.id.tvTodayMid);
    }

    private void setupViewModel() {
        viewModel = new ViewModelProvider(this).get(SnoringViewModel.class);

        viewModel.todayEpisodes.observe(this, episodes -> {
            currentEpisodes = (episodes != null) ? episodes : new ArrayList<>();
            populateTimeline(currentEpisodes);
        });

        viewModel.todaySummary.observe(this, summary -> {
            if (summary != null) populateDashboard(summary);
        });

        viewModel.last7Days.observe(this, summaries -> {
            // Process the data to ensure 7 days
            List<DailySummary> full7Days = viewModel.getPadded7Days(summaries);

            // Pass the full 7 days to the chart
            populateBarChart(full7Days);

            // For comparison, you still just need the raw data (which contains today/yesterday)
            if (summaries != null && !summaries.isEmpty()) {
                SnoringViewModel.ComparisonResult cmp = viewModel.buildComparison(summaries);
                populateComparison(cmp);
            }
        });
    }

    private void populateTimeline(List<SnoringEpisode> episodes) {
        timelineContainer.removeAllViews();

        if (episodes == null || episodes.isEmpty()) {
            addEmptyStateMessage();
            return;
        }

        LinkedHashMap<String, List<SnoringEpisode>> grouped = new LinkedHashMap<>();
        for (SnoringEpisode ep : episodes) {
            String timeKey = HHMM_FORMAT.format(new Date(ep.startTimeMs));
            grouped.computeIfAbsent(timeKey, k -> new ArrayList<>()).add(ep);
        }

        int groupIndex = 0;
        for (Map.Entry<String, List<SnoringEpisode>> entry : grouped.entrySet()) {
            if (groupIndex >= MAX_TIMELINE_ROWS) break;

            List<SnoringEpisode> group = entry.getValue();
            String dominantIntensity = getDominantIntensity(group);

            LinearLayout row = buildTimelineRow(entry.getKey(), group.size(), dominantIntensity, groupIndex);
            timelineContainer.addView(row);

            View spacer = new View(this);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(10)));
            timelineContainer.addView(spacer);

            groupIndex++;
        }
    }

    private String getDominantIntensity(List<SnoringEpisode> group) {
        int h = 0, m = 0, l = 0;
        for (SnoringEpisode ep : group) {
            if ("High".equals(ep.intensity)) h++;
            else if ("Medium".equals(ep.intensity)) m++;
            else l++;
        }
        return (h >= m && h >= l) ? "High" : (m >= l) ? "Medium" : "Low";
    }

    private void addEmptyStateMessage() {
        TextView empty = new TextView(this);
        empty.setText("No snoring episodes detected");
        empty.setTextColor(Color.parseColor("#99FFFFFF"));
        timelineContainer.addView(empty);
    }

    private LinearLayout buildTimelineRow(String timeLabel, int count, String intensity, int groupIndex) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTime = new TextView(this);
        tvTime.setText(timeLabel);
        tvTime.setTextColor(Color.WHITE);
        tvTime.setLayoutParams(new LinearLayout.LayoutParams(dpToPx(70), ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout pill = new LinearLayout(this);
        pill.setBackgroundResource("High".equals(intensity) ? R.drawable.timeline_pill_strong : R.drawable.timeline_pill_mild);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dpToPx(12), 0, dpToPx(12), 0);

        View dot = new View(this);
        dot.setBackgroundResource("High".equals(intensity) ? R.drawable.dot_strong : R.drawable.dot_mild);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dpToPx(6), dpToPx(6));
        dotParams.setMarginEnd(dpToPx(6));
        dot.setLayoutParams(dotParams);

        TextView tvLabel = new TextView(this);
        tvLabel.setTextColor("High".equals(intensity) ? Color.parseColor("#FF6B6B") : Color.parseColor("#FFCC66"));
        tvLabel.setText(String.format("%s (%d episode%s)", "High".equals(intensity) ? "Snoring" : "Mild", count, count > 1 ? "s" : ""));

        pill.addView(dot);
        pill.addView(tvLabel);

        ImageView btnPlay = new ImageView(this);
        btnPlay.setImageResource(android.R.drawable.ic_media_play);
        btnPlay.setColorFilter(Color.parseColor("#7796CB"));
        LinearLayout.LayoutParams playParams = new LinearLayout.LayoutParams(dpToPx(28), dpToPx(28));
        playParams.setMarginStart(dpToPx(10));
        btnPlay.setLayoutParams(playParams);
        btnPlay.setOnClickListener(v -> openPlayerForGroup(groupIndex));

        row.addView(tvTime);
        row.addView(pill);
        row.addView(btnPlay);
        return row;
    }

    private void openPlayerForGroup(int groupIndex) {
        if (currentEpisodes.isEmpty()) return;

        LinkedHashMap<String, List<SnoringEpisode>> grouped = new LinkedHashMap<>();
        for (SnoringEpisode ep : currentEpisodes) {
            grouped.computeIfAbsent(HHMM_FORMAT.format(new Date(ep.startTimeMs)), k -> new ArrayList<>()).add(ep);
        }

        List<List<SnoringEpisode>> groups = new ArrayList<>(grouped.values());
        SnoringEpisode ep = groups.get(groupIndex).get(0);
        float displayDuration = Math.min(ep.durationSec, MAX_CLIP_DURATION_SEC);

        SnoringPlayerSheet.newInstance(
                HHMM_FORMAT.format(new Date(ep.startTimeMs)),
                formatDuration((long)(displayDuration * 1000)),
                String.format(Locale.getDefault(), "%.0f dB avg", ep.avgAmplitude),
                ep.intensity,
                ep.audioFilePath
        ).show(getSupportFragmentManager(), "player");
    }

    private void populateDashboard(DailySummary summary) {
        tvEpisodes.setText(String.valueOf(summary.totalEpisodes));
        tvDuration.setText(summary.totalSnoringDurationSec < 60 ? (int) summary.totalSnoringDurationSec + "s" : (int)(summary.totalSnoringDurationSec / 60) + "m");

        String dominant = (summary.highEpisodes >= summary.mediumEpisodes && summary.highEpisodes >= summary.lowEpisodes) ? "High" : (summary.mediumEpisodes >= summary.lowEpisodes) ? "Med" : "Low";
        tvIntensity.setText(dominant);

        tvFrequency.setText(String.format(Locale.getDefault(), "%.1f / hr", summary.frequencyPerHour));

        float riskScore = Math.min(((summary.totalEpisodes / 20f * 0.6f) + ((summary.highEpisodes * 1.0f + summary.mediumEpisodes * 0.5f) / Math.max(summary.totalEpisodes, 1) * 0.4f)) * 100f, 99f);
        tvRiskScore.setText("Est. Score: " + (int) riskScore + " / 100");

        tvRiskLevel.setText(riskScore >= 80 ? "Probable High Risk" : riskScore >= 50 ? "Probable Moderate Risk" : "Probable Low Risk");
        tvRiskLevel.setTextColor(riskScore >= 80 ? Color.parseColor("#FF6B6B") : riskScore >= 50 ? Color.parseColor("#FFCC66") : Color.parseColor("#66BB6A"));

        updateRiskRing((int) riskScore);
    }

    private void updateRiskRing(int score) {
        riskRingChart.setCenterText(score + "%");
        List<PieEntry> entries = new ArrayList<>(Arrays.asList(new PieEntry(score), new PieEntry(100 - score)));
        PieDataSet ds = new PieDataSet(entries, "");
        ds.setColors(Color.parseColor("#FF6B6B"), Color.parseColor("#22FF6B6B"));
        ds.setDrawValues(false);
        riskRingChart.setData(new PieData(ds));
        riskRingChart.invalidate();
    }

    private void populateBarChart(List<DailySummary> trackedDays) {


        if (trackedDays == null || trackedDays.isEmpty()) return;

        ArrayList<BarEntry> entries = new ArrayList<>();
        ArrayList<String> dayLabels = new ArrayList<>();

        // Date formatter for parsing your backend string
        SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        // Formatter to get the short day name (e.g., "Sat")
        SimpleDateFormat outputFormat = new SimpleDateFormat("EEE", Locale.getDefault());

        for (int i = 0; i < trackedDays.size(); i++) {
            DailySummary s = trackedDays.get(i);
            entries.add(new BarEntry(i, s.totalEpisodes));

            try {
                Date date = inputFormat.parse(s.date); // Use .date as per your model
                if (date != null) {
                    dayLabels.add(outputFormat.format(date)); // Adds "Sat", "Sun", etc.
                }
            } catch (Exception e) {
                dayLabels.add("?"); // Fallback
            }
        }
// --- CALCULATE DATA MAX ---
        float maxEpisodes = 0;
        for (DailySummary s : trackedDays) {
            if (s.totalEpisodes > maxEpisodes) maxEpisodes = s.totalEpisodes;
        }

        // --- Y-AXIS CONFIGURATION ---
        barChart.getAxisLeft().setAxisMinimum(0f);
        barChart.getAxisLeft().setTextColor(Color.WHITE);
        barChart.getAxisRight().setTextColor(Color.WHITE);
        barChart.getAxisRight().setEnabled(false);

        // If max is under 20, force the ceiling to 20 so it always shows 0, 5, 10, 15, 20.
        // If it's over 20, just use the max value + a buffer.
        if (maxEpisodes <= 20) {
            barChart.getAxisLeft().setAxisMaximum(20f);
            barChart.getAxisLeft().setLabelCount(5, true); // Force 5 labels: 0, 5, 10, 15, 20
        } else {
            // Dynamic scaling if over 20
            barChart.getAxisLeft().resetAxisMaximum(); // Let it auto-scale
            barChart.getAxisLeft().setLabelCount(6, false); // Allow auto-calculation
        }

        barChart.getAxisLeft().setGranularity(1f); // Ensures integers only
        // Configure Data
        BarDataSet dataSet = new BarDataSet(entries, "Episodes");
        dataSet.setColor(Color.parseColor("#7796CB"));
        dataSet.setDrawValues(false); // Clean look

        BarData data = new BarData(dataSet);
        barChart.setData(data);

        // --- CHART STYLING ---
        XAxis xAxis = barChart.getXAxis();
        xAxis.setValueFormatter(new IndexAxisValueFormatter(dayLabels));
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setTextColor(Color.WHITE); // SETTING TEXT COLOR TO WHITE
        xAxis.setDrawGridLines(false);
        xAxis.setGranularity(1f);


        // Also set Y-Axis labels to white
        barChart.getAxisLeft().setTextColor(Color.WHITE);
        barChart.getAxisRight().setTextColor(Color.WHITE);
        barChart.getAxisLeft().setAxisMinimum(0f);
        barChart.getAxisLeft().setGranularity(1f);
        barChart.getAxisLeft().setTextColor(Color.WHITE);
        barChart.getAxisRight().setEnabled(false);

        // Remove the description label
        barChart.getDescription().setEnabled(false);

        // Hide Legend if you don't want it (the "Episodes" text at the bottom)
        barChart.getLegend().setEnabled(false);

        barChart.invalidate(); // Refresh
    }

    // Inside SnoringActivity.java
// Inside SnoringActivity.java

    private void populateComparison(SnoringViewModel.ComparisonResult cmp) {
        if (cmp == null) return;

        // 1. Update Labels dynamically
        tvTodayLabel.setText(cmp.todayDateStr != null ? cmp.todayDateStr.toUpperCase() : "LATEST");

        // If we have no previous data ("N/A"), change label to reflect that
        if ("N/A".equals(cmp.yesterdayDateStr)) {
            tvYesterdayLabel.setText("PREVIOUS");
        } else {
            tvYesterdayLabel.setText(cmp.yesterdayDateStr.toUpperCase());
        }

        // 2. Update Numbers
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

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}