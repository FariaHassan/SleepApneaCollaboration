package com.example.sleepapnea2;

import android.content.SharedPreferences;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.*;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.example.sleepapnea2.R;

import java.text.SimpleDateFormat;
import java.util.*;

public class SnoringActivity extends AppCompatActivity {

    private SnoringViewModel viewModel;
    private MediaPlayer mediaPlayer;

    // Top stat TextViews
    private TextView tvEpisodes, tvDuration, tvIntensity;

    // Timeline play buttons (ImageView from your layout)
    private ImageView btnPlay1, btnPlay2, btnPlay3;

    // Timeline time/label TextViews
    private TextView tvTime1, tvLabel1;
    private TextView tvTime2, tvLabel2;
    private TextView tvTime3, tvLabel3;

    // Chart
    private BarChart barChart;

    // Comparison
    private TextView tvYesterdayHigh, tvYesterdayMid;
    private TextView tvTodayHigh,     tvTodayMid;

    // Risk
    private TextView tvRiskLevel, tvRiskScore;

    // Holds paths to currently loaded episodes for playback
    private List<SnoringEpisode> currentEpisodes = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_snoring);

        bindViews();
        setupViewModel();
        setupPlayButtons();
        // ADD THIS
        checkAndRunAnalysis();

    }

    // ── View binding ─────────────────────────────────────────────

    private void bindViews() {
        tvEpisodes  = findViewById(R.id.tvEpisodes);
        tvDuration  = findViewById(R.id.tvDuration);
        tvIntensity = findViewById(R.id.tvIntensity);

        btnPlay1 = findViewById(R.id.btnPlay1);
        btnPlay2 = findViewById(R.id.btnPlay2);
        btnPlay3 = findViewById(R.id.btnPlay3);

        barChart = findViewById(R.id.barChart);

        tvYesterdayHigh = findViewById(R.id.tvYesterdayHigh);
        tvYesterdayMid  = findViewById(R.id.tvYesterdayMid);
        tvTodayHigh     = findViewById(R.id.tvTodayHigh);
        tvTodayMid      = findViewById(R.id.tvTodayMid);

        tvRiskLevel = findViewById(R.id.tvRiskLevel);
        tvRiskScore = findViewById(R.id.tvRiskScore);

        // Make ImageViews clickable
        btnPlay1.setClickable(true); btnPlay1.setFocusable(true);
        btnPlay2.setClickable(true); btnPlay2.setFocusable(true);
        btnPlay3.setClickable(true); btnPlay3.setFocusable(true);
    }

    // ── ViewModel observers ──────────────────────────────────────

    private void setupViewModel() {
        viewModel = new ViewModelProvider(this).get(SnoringViewModel.class);

        // Today's episodes → populate timeline
        viewModel.todayEpisodes.observe(this, episodes -> {
            currentEpisodes = episodes != null ? episodes : new ArrayList<>();
            populateTimeline(currentEpisodes);
        });

        // Today's summary → populate dashboard cards
        viewModel.todaySummary.observe(this, summary -> {
            if (summary == null) return;
            populateDashboard(summary);
        });

        // Last 7 days → bar chart + comparison
        viewModel.last7Days.observe(this, summaries -> {
            if (summaries == null || summaries.isEmpty()) return;
            populateBarChart(summaries);

            SnoringViewModel.ComparisonResult cmp = viewModel.buildComparison(summaries);
            if (cmp != null) {
                populateComparison(cmp);
            } else {
                // Only 1 day of data — show today vs 0
                tvYesterdayHigh.setText("0 High Episodes");
                tvYesterdayMid.setText("0 Mid Episodes");
                tvTodayHigh.setText(summaries.get(0).highEpisodes + " High Episodes");
                tvTodayMid.setText(summaries.get(0).mediumEpisodes + " Mid Episodes");
            }
        });

        // Analysis state (show loading / toast)
        viewModel.getAnalysisState().observe(this, state -> {
            switch (state) {
                case LOADING: Toast.makeText(this, "Analysing recording…", Toast.LENGTH_SHORT).show(); break;
                case SUCCESS: Toast.makeText(this, "Analysis complete!", Toast.LENGTH_SHORT).show(); break;
                case ERROR:   Toast.makeText(this, "Analysis failed", Toast.LENGTH_SHORT).show(); break;
            }
        });
    }

    // ── Timeline population ──────────────────────────────────────

    private void populateTimeline(List<SnoringEpisode> episodes) {

        // Hide all rows first
        findViewById(R.id.timelineRow1).setVisibility(View.GONE);
        findViewById(R.id.timelineRow2).setVisibility(View.GONE);
        findViewById(R.id.timelineRow3).setVisibility(View.GONE);

        if (episodes == null || episodes.isEmpty()) return;

        int[] rowIds  = { R.id.timelineRow1, R.id.timelineRow2, R.id.timelineRow3 };
        int[] timeIds = { R.id.tvTime1,      R.id.tvTime2,      R.id.tvTime3      };
        int[] lblIds  = { R.id.tvLabel1,     R.id.tvLabel2,     R.id.tvLabel3     };

        SimpleDateFormat hhmm = new SimpleDateFormat("HH:mm", Locale.getDefault());

        for (int i = 0; i < Math.min(3, episodes.size()); i++) {
            SnoringEpisode ep = episodes.get(i);

            // Show the row
            findViewById(rowIds[i]).setVisibility(View.VISIBLE);

            // Set time
            TextView tvTime = findViewById(timeIds[i]);
            tvTime.setText(hhmm.format(new Date(ep.startTimeMs)));

            // Set label + color based on intensity
            TextView tvLbl = findViewById(lblIds[i]);
            if (ep.intensity.equals("High")) {
                tvLbl.setText("Snoring");
                tvLbl.setTextColor(android.graphics.Color.parseColor("#FF6B6B"));
            } else if (ep.intensity.equals("Medium")) {
                tvLbl.setText("Mild Snoring");
                tvLbl.setTextColor(android.graphics.Color.parseColor("#FFCC66"));
            } else {
                tvLbl.setText("Mild Snoring");
                tvLbl.setTextColor(android.graphics.Color.parseColor("#FFCC66"));
            }
        }
    }

    // ── Dashboard population ─────────────────────────────────────

    private void populateDashboard(DailySummary summary) {
        if (summary.totalEpisodes == 0) {

            tvRiskLevel.setText("NO SNORING DETECTED");
            tvRiskScore.setText("Score: 0 / 100");
            tvEpisodes.setText("0");
            tvDuration.setText("0m");
            tvIntensity.setText("-");

            return;
        }
        // Stat cards
        tvEpisodes.setText(String.valueOf(summary.totalEpisodes));

        if (summary.totalSnoringDurationSec < 60) {
            tvDuration.setText((int) summary.totalSnoringDurationSec + "s");
        } else {
            int totalMin = (int)(summary.totalSnoringDurationSec / 60);
            tvDuration.setText(totalMin + "m");
        }

        // Intensity: show dominant level
        String dominant = "Low";
        if (summary.highEpisodes >= summary.mediumEpisodes && summary.highEpisodes >= summary.lowEpisodes)
            dominant = "High";
        else if (summary.mediumEpisodes >= summary.lowEpisodes)
            dominant = "Med";
        tvIntensity.setText(dominant);

        // Risk ring + level
        float riskScore = Math.min(summary.highestConfidence * 100f, 95f);

// cap at 95 so 100% is only shown for extreme cases
        tvRiskScore.setText("Score: " + (int) riskScore + " / 100");

        if (riskScore >= 80) {
            tvRiskLevel.setText("High Risk");
            tvRiskLevel.setTextColor(android.graphics.Color.parseColor("#FF6B6B"));
        } else if (riskScore >= 50) {
            tvRiskLevel.setText("Moderate");
            tvRiskLevel.setTextColor(android.graphics.Color.parseColor("#FFCC66"));
        } else {
            tvRiskLevel.setText("Low Risk");
            tvRiskLevel.setTextColor(android.graphics.Color.parseColor("#66BB6A"));
        }

        // Update PieChart ring
        updateRiskRing((int) riskScore);
    }

    private void updateRiskRing(int score) {
        com.github.mikephil.charting.charts.PieChart ring = findViewById(R.id.riskRingChart);
        if (ring == null) return;

        ring.setDrawHoleEnabled(true);
        ring.setHoleRadius(70f);
        ring.setHoleColor(android.graphics.Color.TRANSPARENT);
        ring.setTransparentCircleRadius(0f);
        ring.getLegend().setEnabled(false);
        ring.getDescription().setEnabled(false);
        ring.setTouchEnabled(false);
        ring.setDrawCenterText(true);
        ring.setCenterText(score + "%");
        ring.setCenterTextSize(11f);
        ring.setCenterTextColor(android.graphics.Color.parseColor("#FF6B6B"));

        List<PieEntry> entries = new ArrayList<>();
        entries.add(new PieEntry(score));
        entries.add(new PieEntry(100 - score));

        PieDataSet ds = new PieDataSet(entries, "");
        ds.setColors(new int[]{
                android.graphics.Color.parseColor("#FF6B6B"),
                android.graphics.Color.parseColor("#22FF6B6B")
        });
        ds.setDrawValues(false);
        ring.setData(new PieData(ds));
        ring.invalidate();
    }

    // ── Bar Chart ────────────────────────────────────────────────

    private void populateBarChart(List<DailySummary> last7) {
        // last7 is DESC, reverse to show Mon→Sun
        List<DailySummary> ordered = new ArrayList<>(last7);
        Collections.reverse(ordered);

        List<BarEntry> entries = new ArrayList<>();
        String[] labels = new String[ordered.size()];
        SimpleDateFormat dayFmt = new SimpleDateFormat("EEE", Locale.getDefault());

        for (int i = 0; i < ordered.size(); i++) {
            entries.add(new BarEntry(i, ordered.get(i).totalEpisodes));
            try {
                SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
                labels[i] = dayFmt.format(df.parse(ordered.get(i).date));
            } catch (Exception e) {
                labels[i] = String.valueOf(i);
            }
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

        // Find the max episode count to set a clean upper bound
        int maxEpisodes = 0;
        for (DailySummary s : ordered) {
            if (s.totalEpisodes > maxEpisodes) maxEpisodes = s.totalEpisodes;
        }

// Round up to nearest 5 and add headroom (+5)
        int axisMax = ((maxEpisodes / 5) + 1) * 5 + 5;
        if (axisMax < 10) axisMax = 10; // minimum sensible range when all zeros

        YAxis leftAxis = barChart.getAxisLeft();
        leftAxis.setAxisMinimum(0f);           // forces 0 as the floor — no negatives
        leftAxis.setAxisMaximum(axisMax);      // highest value + 5 headroom
        leftAxis.setGranularity(5f);           // forces steps of 5 (0,5,10,15,20...)
        leftAxis.setLabelCount(  (axisMax / 5) + 1, true );
        leftAxis.setTextColor(android.graphics.Color.WHITE);
        leftAxis.setDrawGridLines(true);
        leftAxis.setGridColor(android.graphics.Color.parseColor("#22FFFFFF"));

        barChart.getAxisRight().setEnabled(false);
        barChart.animateY(800);
        barChart.invalidate();
    }
    private void checkAndRunAnalysis() {
        SharedPreferences prefs = getSharedPreferences("SleepPrefs", MODE_PRIVATE);

        boolean recordingReady = prefs.getBoolean("recording_ready", false);
        String  wavPath        = prefs.getString("last_wav_path",    null);
        long    startMs        = prefs.getLong("recording_start_ms", 0);
        float   durationSec   = prefs.getFloat("sleep_duration_sec", 0);

        if (recordingReady && wavPath != null) {
            // New recording exists → run analysis
            Toast.makeText(this, "Analysing your sleep...", Toast.LENGTH_SHORT).show();
            startAnalysis(wavPath, startMs, durationSec);

            // Clear flag so it doesn't re-run next time
            prefs.edit().putBoolean("recording_ready", false).apply();

        } else {
            // No new recording → load previous results from Room DB
            // LiveData in setupViewModel() handles this automatically
            Toast.makeText(this, "Showing previous results", Toast.LENGTH_SHORT).show();
        }
    }
    // ── Comparison card ──────────────────────────────────────────

    private void populateComparison(SnoringViewModel.ComparisonResult cmp) {
        tvYesterdayHigh.setText(cmp.yesterdayHigh + " High Episodes");
        tvYesterdayMid.setText(cmp.yesterdayMedium + " Mid Episodes");
        tvTodayHigh.setText(cmp.todayHigh + " High Episodes");
        tvTodayMid.setText(cmp.todayMedium + " Mid Episodes");
    }

    // ── Play buttons ─────────────────────────────────────────────

    private void setupPlayButtons() {
        btnPlay1.setOnClickListener(v -> openPlayer(0));
        btnPlay2.setOnClickListener(v -> openPlayer(1));
        btnPlay3.setOnClickListener(v -> openPlayer(2));
    }

    private void openPlayer(int index) {
        if (index >= currentEpisodes.size()) {
            Toast.makeText(this, "No episode data yet", Toast.LENGTH_SHORT).show();
            return;
        }
        SnoringEpisode ep = currentEpisodes.get(index);
        SimpleDateFormat hhmm = new SimpleDateFormat("HH:mm", Locale.getDefault());

        SnoringPlayerSheet sheet = SnoringPlayerSheet.newInstance(
                hhmm.format(new Date(ep.startTimeMs)),
                formatDuration((long)(ep.durationSec * 1000)),
                String.format(Locale.getDefault(), "%.0f dB avg", ep.avgAmplitude * 90),
                String.format(Locale.getDefault(), "%.0f dB",     ep.peakAmplitude * 90),
                ep.intensity,
                ep.audioFilePath
        );
        sheet.show(getSupportFragmentManager(), "player");
    }





    // ── Helpers ──────────────────────────────────────────────────

    private String formatDuration(long ms) {
        long sec = ms / 1000;
        long min = sec / 60;
        sec = sec % 60;
        return min + " min " + sec + " sec";
    }

    // ── Public API to trigger analysis ───────────────────────────

    /**
     * Call this after a night recording finishes.
     * wavPath           : full path to WAV file
     * recordingStartMs  : epoch ms from System.currentTimeMillis() when recording started
     * sleepDurationSec  : length of the recording in seconds
     */
    public void startAnalysis(String wavPath, long recordingStartMs, float sleepDurationSec) {
        viewModel.analyseRecording(wavPath, recordingStartMs, sleepDurationSec);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (mediaPlayer != null) {
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }
}
