package com.example.sleepapnea2;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.*;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;

import java.text.SimpleDateFormat;
import java.util.*;

public class SnoringActivity extends AppCompatActivity {

    private SnoringViewModel viewModel;

    // Max timeline entries shown + max clip duration
    private static final int   MAX_TIMELINE_ROWS    = 3;
    private static final float MAX_CLIP_DURATION_SEC = 7.0f;

    // Stat cards
    private TextView tvEpisodes, tvDuration, tvIntensity;

    // Risk banner
    private TextView tvRiskLevel, tvRiskScore;
    private PieChart riskRingChart;

    // Dynamic timeline container
    private LinearLayout timelineContainer;

    // Bar chart
    private BarChart barChart;

    // Comparison
    private TextView tvYesterdayHigh, tvYesterdayMid;
    private TextView tvTodayHigh,     tvTodayMid;

    // Bottom nav
    private View navHome, navSnoring, navInsomnia, navUser;

    // Episode list for playback
    private List<SnoringEpisode> currentEpisodes = new ArrayList<>();

    // ═══════════════════════════════════════════════════════════
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_snoring);

        bindViews();
        setupViewModel();
        setupBottomNav();
        checkAndRunAnalysis();
    }

    // ════════════════════════════════════════════════════════════
    // BIND VIEWS
    // ════════════════════════════════════════════════════════════
    private void bindViews() {
        tvEpisodes  = findViewById(R.id.tvEpisodes);
        tvDuration  = findViewById(R.id.tvDuration);
        tvIntensity = findViewById(R.id.tvIntensity);

        tvRiskLevel   = findViewById(R.id.tvRiskLevel);
        tvRiskScore   = findViewById(R.id.tvRiskScore);
        riskRingChart = findViewById(R.id.riskRingChart);

        timelineContainer = findViewById(R.id.timelineContainer);

        barChart = findViewById(R.id.barChart);

        tvYesterdayHigh = findViewById(R.id.tvYesterdayHigh);
        tvYesterdayMid  = findViewById(R.id.tvYesterdayMid);
        tvTodayHigh     = findViewById(R.id.tvTodayHigh);
        tvTodayMid      = findViewById(R.id.tvTodayMid);


    }

    // ════════════════════════════════════════════════════════════
    // VIEWMODEL OBSERVERS
    // ════════════════════════════════════════════════════════════
    private void setupViewModel() {
        viewModel = new ViewModelProvider(this).get(SnoringViewModel.class);

        viewModel.todayEpisodes.observe(this, episodes -> {
            currentEpisodes = (episodes != null) ? episodes : new ArrayList<>();
            populateTimeline(currentEpisodes);
        });

        viewModel.todaySummary.observe(this, summary -> {
            if (summary == null) return;
            populateDashboard(summary);
        });

        viewModel.last7Days.observe(this, summaries -> {
            populateBarChart(summaries);
            if (summaries != null && !summaries.isEmpty()) {
                SnoringViewModel.ComparisonResult cmp = viewModel.buildComparison(summaries);
                if (cmp != null) {
                    populateComparison(cmp);
                } else {
                    tvYesterdayHigh.setText("0 High Episodes");
                    tvYesterdayMid.setText("0 Mid Episodes");
                    tvTodayHigh.setText(summaries.get(0).highEpisodes + " High Episodes");
                    tvTodayMid.setText(summaries.get(0).mediumEpisodes + " Mid Episodes");
                }
            }
        });

        viewModel.getAnalysisState().observe(this, state -> {
            switch (state) {
                case LOADING:
                    Toast.makeText(this, "Analysing recording…", Toast.LENGTH_SHORT).show();
                    break;
                case SUCCESS:
                    Toast.makeText(this, "Analysis complete!", Toast.LENGTH_SHORT).show();
                    break;
                case ERROR:
                    Toast.makeText(this, "Analysis failed", Toast.LENGTH_SHORT).show();
                    break;
            }
        });
    }

    // ════════════════════════════════════════════════════════════
    // TIMELINE
    // Rules:
    //  1. Group episodes by unique HH:mm
    //  2. Show MAX 3 groups only
    //  3. Each episode's clip is capped at 7 seconds
    // ════════════════════════════════════════════════════════════
    private void populateTimeline(List<SnoringEpisode> episodes) {
        timelineContainer.removeAllViews();

        if (episodes == null || episodes.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No snoring episodes detected");
            empty.setTextColor(android.graphics.Color.parseColor("#99FFFFFF"));
            empty.setTextSize(13f);
            empty.setPadding(0, 8, 0, 8);
            timelineContainer.addView(empty);
            return;
        }

        SimpleDateFormat hhmm = new SimpleDateFormat("HH:mm", Locale.getDefault());

        // Group by unique HH:mm — preserves chronological order
        LinkedHashMap<String, List<SnoringEpisode>> grouped = new LinkedHashMap<>();
        for (SnoringEpisode ep : episodes) {
            String timeKey = hhmm.format(new Date(ep.startTimeMs));
            if (!grouped.containsKey(timeKey)) {
                grouped.put(timeKey, new ArrayList<>());
            }
            grouped.get(timeKey).add(ep);
        }

        // Show only up to MAX_TIMELINE_ROWS (3) groups
        int groupIndex = 0;
        for (Map.Entry<String, List<SnoringEpisode>> entry : grouped.entrySet()) {

            if (groupIndex >= MAX_TIMELINE_ROWS) break; // stop at 3

            String timeLabel           = entry.getKey();
            List<SnoringEpisode> group = entry.getValue();
            int episodeCount           = group.size();

            // Dominant intensity for this group
            int high = 0, medium = 0, low = 0;
            for (SnoringEpisode ep : group) {
                if ("High".equals(ep.intensity))        high++;
                else if ("Medium".equals(ep.intensity)) medium++;
                else                                     low++;
            }
            String dominantIntensity = (high >= medium && high >= low) ? "High"
                    : (medium >= low) ? "Medium" : "Low";

            LinearLayout row = buildTimelineRow(
                    timeLabel, episodeCount, dominantIntensity, groupIndex);
            timelineContainer.addView(row);

            // Spacing between rows
            View spacer = new View(this);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(10));
            spacer.setLayoutParams(sp);
            timelineContainer.addView(spacer);

            groupIndex++;
        }

        // If there are more than 3 groups, show a "more" hint
        int totalGroups = grouped.size();
        if (totalGroups > MAX_TIMELINE_ROWS) {
            TextView tvMore = new TextView(this);
            int remaining = totalGroups - MAX_TIMELINE_ROWS;
            tvMore.setText("+ " + remaining + " more episode"
                    + (remaining > 1 ? "s" : "") + " detected");
            tvMore.setTextColor(android.graphics.Color.parseColor("#80FFFFFF"));
            tvMore.setTextSize(12f);
            tvMore.setPadding(0, dpToPx(4), 0, 0);
            timelineContainer.addView(tvMore);
        }
    }

    /**
     * Builds one timeline row:
     * [HH:mm]  [● Snoring (N episodes)]  [▶]
     *
     * Play button plays ONLY the snoring clip for this group,
     * capped at MAX_CLIP_DURATION_SEC (7 seconds).
     */
    private LinearLayout buildTimelineRow(
            String timeLabel, int episodeCount,
            String intensity, final int groupIndex) {

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        // Time label
        TextView tvTime = new TextView(this);
        tvTime.setText(timeLabel);
        tvTime.setTextColor(android.graphics.Color.WHITE);
        tvTime.setTextSize(15f);
        tvTime.setLayoutParams(new LinearLayout.LayoutParams(
                dpToPx(70), ViewGroup.LayoutParams.WRAP_CONTENT));

        // Pill
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(android.view.Gravity.CENTER_VERTICAL);
        pill.setBackgroundResource("High".equals(intensity)
                ? R.drawable.timeline_pill_strong
                : R.drawable.timeline_pill_mild);
        pill.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dpToPx(36)));
        pill.setPadding(dpToPx(12), 0, dpToPx(12), 0);

        // Dot
        View dot = new View(this);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(
                dpToPx(6), dpToPx(6));
        dotParams.setMarginEnd(dpToPx(6));
        dot.setLayoutParams(dotParams);
        dot.setBackgroundResource("High".equals(intensity)
                ? R.drawable.dot_strong : R.drawable.dot_mild);

        // Label
        TextView tvLabel = new TextView(this);
        tvLabel.setTextColor("High".equals(intensity)
                ? android.graphics.Color.parseColor("#FF6B6B")
                : android.graphics.Color.parseColor("#FFCC66"));
        tvLabel.setTextSize(13f);
        String labelText = "High".equals(intensity) ? "Snoring" : "Mild Snoring";
        String countText = episodeCount == 1
                ? " (1 episode)" : " (" + episodeCount + " episodes)";
        tvLabel.setText(labelText + countText);

        pill.addView(dot);
        pill.addView(tvLabel);

        // Play button
        ImageView btnPlay = new ImageView(this);
        btnPlay.setImageResource(android.R.drawable.ic_media_play);
        LinearLayout.LayoutParams playParams = new LinearLayout.LayoutParams(
                dpToPx(28), dpToPx(28));
        playParams.setMarginStart(dpToPx(10));
        btnPlay.setLayoutParams(playParams);
        btnPlay.setColorFilter(android.graphics.Color.parseColor("#7796CB"));
        btnPlay.setClickable(true);
        btnPlay.setFocusable(true);
        btnPlay.setOnClickListener(v -> openPlayerForGroup(groupIndex));

        row.addView(tvTime);
        row.addView(pill);
        row.addView(btnPlay);

        return row;
    }

    /**
     * Opens player for the first episode of the group.
     * The clip played is capped at MAX_CLIP_DURATION_SEC (7 seconds).
     * Clipping is done here by passing a trimmed duration to the sheet,
     * and AudioProcessor already saves clips trimmed to this length.
     */
    private void openPlayerForGroup(int groupIndex) {
        if (currentEpisodes.isEmpty()) {
            Toast.makeText(this, "No episode data yet", Toast.LENGTH_SHORT).show();
            return;
        }

        SimpleDateFormat hhmm = new SimpleDateFormat("HH:mm", Locale.getDefault());
        LinkedHashMap<String, List<SnoringEpisode>> grouped = new LinkedHashMap<>();
        for (SnoringEpisode ep : currentEpisodes) {
            String timeKey = hhmm.format(new Date(ep.startTimeMs));
            if (!grouped.containsKey(timeKey)) grouped.put(timeKey, new ArrayList<>());
            grouped.get(timeKey).add(ep);
        }

        List<List<SnoringEpisode>> groups = new ArrayList<>(grouped.values());
        if (groupIndex >= groups.size()) return;

        SnoringEpisode ep = groups.get(groupIndex).get(0);

        // Cap display duration at 7 seconds
        float displayDuration = Math.min(ep.durationSec, MAX_CLIP_DURATION_SEC);

        // Debug log — verify clip file
        Log.d("PlayButton", "Playing clip: " + ep.audioFilePath
                + " | exists=" + new java.io.File(ep.audioFilePath).exists()
                + " | size=" + new java.io.File(ep.audioFilePath).length() + " bytes"
                + " | duration=" + displayDuration + "s (capped at " + MAX_CLIP_DURATION_SEC + "s)");

        SnoringPlayerSheet sheet = SnoringPlayerSheet.newInstance(
                hhmm.format(new Date(ep.startTimeMs)),
                formatDuration((long)(displayDuration * 1000)),
                String.format(Locale.getDefault(), "%.0f dB avg",
                        ep.avgAmplitude > 0 ? 20 * Math.log10((double) ep.avgAmplitude) + 90 : 0),
                String.format(Locale.getDefault(), "%.0f dB",
                        ep.peakAmplitude > 0 ? 20 * Math.log10((double) ep.peakAmplitude) + 90 : 0),
                ep.intensity,
                ep.audioFilePath
        );
        sheet.show(getSupportFragmentManager(), "player");
    }

    // ════════════════════════════════════════════════════════════
    // DASHBOARD
    // ════════════════════════════════════════════════════════════
    private void populateDashboard(DailySummary summary) {
        if (summary.totalEpisodes == 0) {
            tvRiskLevel.setText("No Snoring Detected");
            tvRiskLevel.setTextColor(android.graphics.Color.parseColor("#66BB6A"));
            tvRiskScore.setText("Est. Score: 0 / 100");
            tvEpisodes.setText("0");
            tvDuration.setText("0s");
            tvIntensity.setText("-");
            updateRiskRing(0);
            return;
        }

        tvEpisodes.setText(String.valueOf(summary.totalEpisodes));

        if (summary.totalSnoringDurationSec < 60) {
            tvDuration.setText((int) summary.totalSnoringDurationSec + "s");
        } else {
            tvDuration.setText((int)(summary.totalSnoringDurationSec / 60) + "m");
        }

        String dominant = "Low";
        if (summary.highEpisodes >= summary.mediumEpisodes
                && summary.highEpisodes >= summary.lowEpisodes) dominant = "High";
        else if (summary.mediumEpisodes >= summary.lowEpisodes) dominant = "Med";
        tvIntensity.setText(dominant);

        // More meaningful risk score based on episode count + intensity

        float episodeFactor   = Math.min(summary.totalEpisodes / 20f, 1.0f);
        float intensityFactor = (summary.highEpisodes * 1.0f + summary.mediumEpisodes * 0.5f)
                / Math.max(summary.totalEpisodes, 1);
        float riskScore       = (episodeFactor * 0.6f + intensityFactor * 0.4f) * 100f;
        riskScore             = Math.min(riskScore, 99f);



        tvRiskScore.setText("Est. Score: " + (int) riskScore + " / 100");

        if (riskScore >= 80) {
            tvRiskLevel.setText("Probable High Risk");
            tvRiskLevel.setTextColor(android.graphics.Color.parseColor("#FF6B6B"));
            tvRiskLevel.setTextSize(18f);
        } else if (riskScore >= 50) {
            tvRiskLevel.setText("Probable Moderate Risk");
            tvRiskLevel.setTextColor(android.graphics.Color.parseColor("#FFCC66"));
            tvRiskLevel.setTextSize(16f);
        } else {
            tvRiskLevel.setText("Probable Low Risk");
            tvRiskLevel.setTextColor(android.graphics.Color.parseColor("#66BB6A"));
            tvRiskLevel.setTextSize(16f);
        }

        TextView tvBannerLabel = findViewById(R.id.tvRiskBannerLabel);
        if (tvBannerLabel != null) tvBannerLabel.setText("PROBABLE RISK LEVEL");

        updateRiskRing((int) riskScore);
    }

    private void updateRiskRing(int score) {
        if (riskRingChart == null) return;
        riskRingChart.setDrawHoleEnabled(true);
        riskRingChart.setHoleRadius(70f);
        riskRingChart.setHoleColor(android.graphics.Color.TRANSPARENT);
        riskRingChart.setTransparentCircleRadius(0f);
        riskRingChart.getLegend().setEnabled(false);
        riskRingChart.getDescription().setEnabled(false);
        riskRingChart.setTouchEnabled(false);
        riskRingChart.setDrawCenterText(true);
        riskRingChart.setCenterText(score + "%");
        riskRingChart.setCenterTextSize(11f);
        riskRingChart.setCenterTextColor(android.graphics.Color.parseColor("#FF6B6B"));

        List<PieEntry> entries = new ArrayList<>();
        entries.add(new PieEntry(score));
        entries.add(new PieEntry(100 - score));

        PieDataSet ds = new PieDataSet(entries, "");
        ds.setColors(new int[]{
                android.graphics.Color.parseColor("#FF6B6B"),
                android.graphics.Color.parseColor("#22FF6B6B")
        });
        ds.setDrawValues(false);
        riskRingChart.setData(new PieData(ds));
        riskRingChart.invalidate();
    }

    // ════════════════════════════════════════════════════════════
    // BAR CHART
    // ════════════════════════════════════════════════════════════
    private void populateBarChart(List<DailySummary> trackedDays) {
        TextView tvNoData = findViewById(R.id.tvNoChartData);

        if (trackedDays == null || trackedDays.isEmpty()) {
            barChart.setVisibility(View.GONE);
            if (tvNoData != null) tvNoData.setVisibility(View.VISIBLE);
            return;
        }
        if (tvNoData != null) tvNoData.setVisibility(View.GONE);
        barChart.setVisibility(View.VISIBLE);

        SimpleDateFormat dbFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        Map<String, DailySummary> byDate = new HashMap<>();
        for (DailySummary s : trackedDays) byDate.put(s.date, s);

        // Always show last 7 days ending today
        List<BarEntry> entries = new ArrayList<>();
        String[] labels = new String[7];
        SimpleDateFormat dayFmt = new SimpleDateFormat("EEE", Locale.getDefault());
        Calendar cursor = Calendar.getInstance();
        cursor.add(Calendar.DATE, -6); // start 6 days ago → ends today
        cursor.set(Calendar.HOUR_OF_DAY, 0);
        cursor.set(Calendar.MINUTE, 0);
        cursor.set(Calendar.SECOND, 0);
        cursor.set(Calendar.MILLISECOND, 0);
        int maxEpisodes = 0;

        for (int i = 0; i < 7; i++) {
            String dateKey   = dbFmt.format(cursor.getTime());
            DailySummary day = byDate.get(dateKey);
            int count        = (day != null) ? day.totalEpisodes : 0;
            entries.add(new BarEntry(i, count));
            labels[i] = dayFmt.format(cursor.getTime());
            if (count > maxEpisodes) maxEpisodes = count;
            cursor.add(Calendar.DATE, 1);
        }

        BarDataSet dataSet = new BarDataSet(entries, "Snoring Episodes");
        dataSet.setColor(android.graphics.Color.parseColor("#7796CB"));
        dataSet.setValueTextColor(android.graphics.Color.WHITE);
        dataSet.setValueTextSize(10f);

        BarData data = new BarData(dataSet);
        data.setBarWidth(0.6f);
        barChart.setData(data);
        barChart.getDescription().setEnabled(false);
        barChart.getLegend().setTextColor(android.graphics.Color.WHITE);
        barChart.setFitBars(true);
        barChart.setBackgroundColor(android.graphics.Color.TRANSPARENT);

        XAxis xAxis = barChart.getXAxis();
        xAxis.setValueFormatter(new IndexAxisValueFormatter(labels));
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setTextColor(android.graphics.Color.WHITE);
        xAxis.setGranularity(1f);
        xAxis.setDrawGridLines(false);

        int axisMax = ((maxEpisodes / 5) + 1) * 5 + 5;
        if (axisMax < 10) axisMax = 10;

        YAxis leftAxis = barChart.getAxisLeft();
        leftAxis.setAxisMinimum(0f);
        leftAxis.setAxisMaximum(axisMax);
        leftAxis.setGranularity(5f);
        leftAxis.setLabelCount((axisMax / 5) + 1, true);
        leftAxis.setTextColor(android.graphics.Color.WHITE);
        leftAxis.setDrawGridLines(true);
        leftAxis.setGridColor(android.graphics.Color.parseColor("#22FFFFFF"));

        barChart.getAxisRight().setEnabled(false);
        barChart.animateY(800);
        barChart.invalidate();
    }

    // ════════════════════════════════════════════════════════════
    // COMPARISON CARD
    // ════════════════════════════════════════════════════════════
    private void populateComparison(SnoringViewModel.ComparisonResult cmp) {
        tvYesterdayHigh.setText(cmp.yesterdayHigh  + " High Episodes");
        tvYesterdayMid.setText(cmp.yesterdayMedium + " Mid Episodes");
        tvTodayHigh.setText(cmp.todayHigh          + " High Episodes");
        tvTodayMid.setText(cmp.todayMedium         + " Mid Episodes");
    }

    // ════════════════════════════════════════════════════════════
    // ANALYSIS TRIGGER
    // ════════════════════════════════════════════════════════════
    private void checkAndRunAnalysis() {
        SharedPreferences prefs = getSharedPreferences("SleepPrefs", MODE_PRIVATE);

        boolean recordingReady = prefs.getBoolean("recording_ready", false);
        String  wavPath        = prefs.getString("last_wav_path",    null);
        long    startMs        = prefs.getLong("recording_start_ms", 0);
        float   durationSec   = prefs.getFloat("sleep_duration_sec", 0);

        // DEBUG — show exactly what SharedPreferences contains
        Toast.makeText(this,
                "ready=" + recordingReady +
                        "\npath=" + (wavPath != null ? "EXISTS" : "NULL") +
                        "\nduration=" + durationSec + "s",
                Toast.LENGTH_LONG).show();

        if (recordingReady && wavPath != null) {
            // Check file actually exists
            java.io.File f = new java.io.File(wavPath);
            Toast.makeText(this,
                    "File exists=" + f.exists() +
                            " size=" + f.length() / 1024 + "KB",
                    Toast.LENGTH_LONG).show();

            Toast.makeText(this, "▶ Running analysis...", Toast.LENGTH_SHORT).show();
            startAnalysis(wavPath, startMs, durationSec);
            prefs.edit().putBoolean("recording_ready", false).apply();

        } else {
            Toast.makeText(this,
                    "❌ No recording found\nready=" + recordingReady +
                            "\nwavPath=" + wavPath,
                    Toast.LENGTH_LONG).show();
        }
    }

    public void startAnalysis(String wavPath, long recordingStartMs, float sleepDurationSec) {
        viewModel.analyseRecording(wavPath, recordingStartMs, sleepDurationSec);
    }

    // ════════════════════════════════════════════════════════════
    // BOTTOM NAV
    // ════════════════════════════════════════════════════════════
    private void setupBottomNav() {
        if (navHome     != null) navHome.setOnClickListener(v -> { });
        if (navInsomnia != null) navInsomnia.setOnClickListener(v -> { });
        if (navUser     != null) navUser.setOnClickListener(v -> { });
    }

    // ════════════════════════════════════════════════════════════
    // HELPERS
    // ════════════════════════════════════════════════════════════
    private String formatDuration(long ms) {
        long sec = ms / 1000;
        long min = sec / 60;
        sec = sec % 60;
        return min + " min " + sec + " sec";
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}