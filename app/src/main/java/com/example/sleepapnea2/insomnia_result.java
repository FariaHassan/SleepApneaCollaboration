package com.example.sleepapnea2;

import android.animation.ObjectAnimator;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Insomnia result screen — the insomnia counterpart of sleep_apnea_result.
 *
 * Same layout and behaviour (gauge, metric bars, 7-day trends, auto-sliding
 * insights, Room history), but every metric is insomnia-specific.
 *
 * SCORING: runs the trained 7-day Gradient Boosting model
 * (assets/insomnia_7day_gb.onnx + assets/model_meta.json) through
 * InsomniaOnnxModel. The gauge, the risk band and the probability text all
 * come from that one model output — there is no rule-based point system in
 * the normal path.
 *
 * 7-DAY WINDOW: the model is fed AVERAGES of the last seven logged days, not
 * today's numbers alone. One short night is not insomnia; DSM-5 requires the
 * problem on at least 3 nights a week. Today's entry is written to Room first,
 * then the most recent seven rows are averaged and handed to the model. With
 * fewer than 7 days logged the screen says so and averages what exists.
 *
 * calculateRuleScore() survives only as a fallback for devices where the
 * model can't be loaded, so the screen doesn't sit at a blank 0%.
 *
 * Heads-up on the gauge: the model is a confident binary classifier, so most
 * predictions land near 0% or near 100% and the dial will often jump between
 * the two rather than sweeping smoothly. That is the model's real output.
 */
public class insomnia_result extends AppCompatActivity {

    // ── Intent extra keys (sent by Insomnia_input) ──
    public static final String PARAM_SLEEP_MIN  = "PARAM_SLEEP_MIN";   // int, minutes
    public static final String PARAM_QUALITY    = "PARAM_QUALITY";     // int, 1..10
    public static final String PARAM_STRESS     = "PARAM_STRESS";      // int, 0..10
    public static final String PARAM_STRESS_MOOD= "PARAM_STRESS_MOOD"; // String
    public static final String PARAM_BMI        = "PARAM_BMI";         // float
    public static final String PARAM_CAFFEINE   = "PARAM_CAFFEINE";    // int, mg
    public static final String PARAM_SCREENTIME = "PARAM_SCREENTIME";  // int, minutes
    public static final String PARAM_WORKHOURS  = "PARAM_WORKHOURS";   // int
    public static final String PARAM_DYSFUNCTION= "PARAM_DYSFUNCTION"; // boolean
    public static final String PARAM_CONDITION  = "PARAM_CONDITION";   // String

    private HalfCircleGaugeView halfCircleGauge;
    private InsomniaTrendGraphView trendLineGraph;

    private TextView tvScoreValue, tvSeverityLabel, tvTodayPrediction;
    /** Optional — shows the raw model output. Null if not present in the layout. */
    private TextView tvModelProbability;
    /** Optional — "based on N of 7 logged days". Null if not in the layout. */
    private TextView tvWindowNotice;
    private TextView statusSleep, statusQuality, statusStress,
            statusCaffeine, statusScreenTime, statusWorkHours;
    private ProgressBar barSleep, barQuality, barStress,
            barCaffeine, barScreenTime, barWorkHours;

    private Button btnHistory, btnSleepTips;

    private ViewPager2 vpRecommendations;
    private final Handler sliderHandler = new Handler();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_insomnia_result);

        bindViews();

        // ================= 1) TODAY'S INPUT =================
        Intent intent = getIntent();
        int   sleepMin   = intent.getIntExtra(PARAM_SLEEP_MIN, 420);   // 7h default
        int   quality    = intent.getIntExtra(PARAM_QUALITY, 5);
        int   stress     = intent.getIntExtra(PARAM_STRESS, 5);
        String mood      = intent.getStringExtra(PARAM_STRESS_MOOD);
        float bmi        = intent.getFloatExtra(PARAM_BMI, 22.0f);
        int   caffeine   = intent.getIntExtra(PARAM_CAFFEINE, 80);
        int   screenTime = intent.getIntExtra(PARAM_SCREENTIME, 30);
        int   workHours  = intent.getIntExtra(PARAM_WORKHOURS, 8);
        boolean dysToday = intent.getBooleanExtra(PARAM_DYSFUNCTION, false);
        String condition = intent.getStringExtra(PARAM_CONDITION);
        if (condition == null) condition = "NONE";

        float sleepHours = sleepMin / 60f;

        Log.d("INSOMNIA_INPUT", "TODAY sleep=" + sleepHours + "h quality=" + quality
                + " stress=" + stress + " bmi=" + bmi + " caffeine=" + caffeine
                + " screen=" + screenTime + " work=" + workHours
                + " dysfunction=" + dysToday + " condition=" + condition);

        // ============ 2) SAVE TODAY, THEN BUILD THE 7-DAY WINDOW ============
        // Save first so today's entry is part of the window.
        saveTodaysRecord(sleepMin, quality, stress, mood, bmi, caffeine,
                screenTime, workHours, dysToday, condition);

        Window w = buildSevenDayWindow(sleepHours, quality, stress, caffeine,
                screenTime, workHours, dysToday);

        Log.d("INSOMNIA_WINDOW", "days=" + w.daysUsed
                + " avgSleep=" + w.avgSleep + " avgQuality=" + w.avgQuality
                + " avgStress=" + w.avgStress + " avgWork=" + w.avgWork
                + " avgScreen=" + w.avgScreen + " avgCaffeine=" + w.avgCaffeine
                + " dysfunctionDays=" + w.dysfunctionDays);

        // ================= 3) SCORE (ONNX model) =================
        // Rule score is only a fallback for when the model can't be loaded.
        float ruleScore = calculateRuleScore(w.avgSleep, Math.round(w.avgQuality),
                Math.round(w.avgStress), Math.round(w.avgCaffeine),
                Math.round(w.avgScreen), Math.round(w.avgWork), condition, bmi);

        float modelProb = -1f;                       // 0..1, or -1 if unavailable
        InsomniaOnnxModel model = InsomniaOnnxModel.get(this);
        if (model != null) {
            modelProb = model.predictProbability(
                    w.avgSleep,               // avg_sleep_duration   (hours)
                    w.avgQuality,             // avg_quality_of_sleep (1..10)
                    Math.max(1f, w.avgStress),// avg_stress_level     (model trained 1..10)
                    w.avgWork,                // avg_work_hours
                    w.avgScreen,              // avg_screen_time_mins
                    w.avgCaffeine,            // avg_caffeine_mg
                    w.dysfunctionDays,        // avg_dysfunction_days (0..7 count)
                    bmi,                      // BMI
                    condition);               // normalised inside the helper
        }

        boolean usingModel = modelProb >= 0f;
        if (!usingModel) {
            Log.w("INSOMNIA_MODEL", "ONNX unavailable - falling back to rule score");
        }

        float insomniaScore = buildDisplayScore(modelProb, ruleScore);

        Log.d("INSOMNIA_MODEL", "modelProb=" + modelProb
                + " ruleScore=" + ruleScore + " displayed=" + insomniaScore
                + " band=" + (usingModel ? InsomniaOnnxModel.riskBand(modelProb) : "rule"));

        // ── ADDED: write the score into the row saveTodaysRecord() just made.
        // Without this the row keeps its "-" placeholder forever and the
        // history screen has nothing to show.
        persistScore(insomniaScore);

        // ================= 4) UI =================
        updateStatusTexts(w);
        animateGauge(insomniaScore);
        animateMetricBars(w);
        updatePredictionBanner(insomniaScore, modelProb, w);
        showModelOutput(modelProb, w);
        showWindowNotice(w);

        setupDynamicInsights(w, condition);

        loadTrends();

        // ================= 5) BUTTONS =================
        btnHistory.setOnClickListener(v ->
                startActivity(new Intent(this, InsomniaHistoryActivity.class)));

        btnSleepTips.setOnClickListener(v -> showSleepTipsDialog());
    }

    private void bindViews() {
        halfCircleGauge   = findViewById(R.id.halfCircleGauge);
        trendLineGraph    = findViewById(R.id.trendLineGraph);
        tvScoreValue      = findViewById(R.id.tvScoreValue);
        tvSeverityLabel   = findViewById(R.id.tvSeverityLabel);
        tvTodayPrediction = findViewById(R.id.tvTodayPrediction);
        // Optional view: add it to activity_insomnia_result.xml to see the
        // live model output. Everything still works if it isn't there.
        tvModelProbability = findViewById(R.id.tvModelProbability);
        tvWindowNotice     = findViewById(R.id.tvWindowNotice);

        statusSleep      = findViewById(R.id.statusSleep);
        statusQuality    = findViewById(R.id.statusQuality);
        statusStress     = findViewById(R.id.statusStress);
        statusCaffeine   = findViewById(R.id.statusCaffeine);
        statusScreenTime = findViewById(R.id.statusScreenTime);
        statusWorkHours  = findViewById(R.id.statusWorkHours);

        barSleep      = findViewById(R.id.barSleep);
        barQuality    = findViewById(R.id.barQuality);
        barStress     = findViewById(R.id.barStress);
        barCaffeine   = findViewById(R.id.barCaffeine);
        barScreenTime = findViewById(R.id.barScreenTime);
        barWorkHours  = findViewById(R.id.barWorkHours);

        vpRecommendations = findViewById(R.id.vpRecommendations);
        btnHistory        = findViewById(R.id.btnHistory);
        btnSleepTips      = findViewById(R.id.btnSleepTips);
    }

    // ══════════════════════════════════════════════════════════════
    //  7-DAY WINDOW
    //  The model is trained on averages of seven consecutive days, so feeding
    //  it a single day's numbers would be using it outside its design. Today's
    //  row has already been written to Room, so the most recent seven rows
    //  (today included) are averaged here.
    // ══════════════════════════════════════════════════════════════

    /** The averaged 7-day window handed to the model. */
    private static class Window {
        float avgSleep, avgQuality, avgStress, avgWork, avgScreen, avgCaffeine;
        int   dysfunctionDays;      // 0..7 count, NOT an average
        int   daysUsed;             // how many rows the window actually covers

        /** True once a full week of entries exists. */
        boolean isComplete() { return daysUsed >= WINDOW_DAYS; }
        int daysRemaining()  { return Math.max(0, WINDOW_DAYS - daysUsed); }
    }

    /** The model was trained on a 7-day window. */
    private static final int WINDOW_DAYS = 7;

    private Window buildSevenDayWindow(float todaySleep, int todayQuality, int todayStress,
                                       int todayCaffeine, int todayScreen, int todayWork,
                                       boolean todayDysfunction) {
        Window w = new Window();

        List<InsomniaRecord> recent = null;
        try {
            // Rolling window: always the most recent WINDOW_DAYS entries.
            // On the 8th day this returns days 2-8, on the 9th days 3-9, and
            // so on. Every entry stays in Room; only the window slides.
            recent = AppDatabase.getInstance(this).insomniaDao().getRecentRecords(WINDOW_DAYS);
        } catch (Exception e) {
            Log.e("INSOMNIA_WINDOW", "could not read history: " + e.getMessage());
        }

        if (recent == null || recent.isEmpty()) {
            // Nothing in the database (first run, or the read failed) — fall
            // back to today's values as a one-day window.
            w.avgSleep = todaySleep;
            w.avgQuality = todayQuality;
            w.avgStress = todayStress;
            w.avgWork = todayWork;
            w.avgScreen = todayScreen;
            w.avgCaffeine = todayCaffeine;
            w.dysfunctionDays = todayDysfunction ? 1 : 0;
            w.daysUsed = 1;
            return w;
        }

        float sleepSum = 0f, qualitySum = 0f, stressSum = 0f;
        float workSum = 0f, screenSum = 0f, caffeineSum = 0f;
        int dysCount = 0;

        for (InsomniaRecord rec : recent) {
            sleepSum    += parseSleepHours(rec.getSleepDuration());
            qualitySum  += parseToFloat(rec.getQuality(), 5f);
            stressSum   += parseStress(rec.getStress());
            workSum     += parseToFloat(rec.getWorkHours(), 8f);
            screenSum   += parseToFloat(rec.getScreenTime(), 30f);
            caffeineSum += parseToFloat(rec.getCaffeine(), 80f);
            if ("Yes".equalsIgnoreCase(rec.getDaytimeDysfunction())) dysCount++;
        }

        int n = recent.size();
        w.avgSleep    = sleepSum / n;
        w.avgQuality  = qualitySum / n;
        w.avgStress   = stressSum / n;
        w.avgWork     = workSum / n;
        w.avgScreen   = screenSum / n;
        w.avgCaffeine = caffeineSum / n;
        w.daysUsed = n;

        // Raw count of days with daytime problems - NOT scaled up to a
        // notional week. Below 7 logged days the reading is marked provisional
        // instead (see isComplete), which is more honest than extrapolating
        // from a partial week.
        w.dysfunctionDays = Math.max(0, Math.min(7, dysCount));

        return w;
    }

    /** Writes today's entry so it becomes part of the 7-day window. */
    private void saveTodaysRecord(int sleepMin, int quality, int stress, String mood,
                                  float bmi, int caffeine, int screenTime, int workHours,
                                  boolean dysfunction, String condition) {
        try {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(
                    "dd MMM yyyy, hh:mm a", Locale.getDefault());
            String now = sdf.format(new java.util.Date());

            int h = sleepMin / 60, m = sleepMin % 60;
            String moodLabel = (mood != null && !mood.isEmpty()) ? prettify(mood) + " · " : "";

            InsomniaRecord record = new InsomniaRecord(
                    now,
                    h + "h " + m + "m",
                    String.valueOf(quality),
                    moodLabel + stress + "/10",
                    String.format(Locale.US, "%.1f", bmi),
                    String.valueOf(caffeine),
                    String.valueOf(screenTime),
                    String.valueOf(workHours),
                    dysfunction ? "Yes" : "No",
                    prettify(condition),
                    "-"                       // score filled in by the model below
            );
            AppDatabase.getInstance(this).insomniaDao().insertRecord(record);
        } catch (Exception e) {
            Log.e("Room_Insomnia", "could not save today's record: " + e.getMessage());
        }
    }

    /**
     * ADDED: writes the computed score into the row saveTodaysRecord() just
     * inserted.
     *
     * saveTodaysRecord() runs first and stores "-" as a placeholder, because at
     * that point the model hasn't run yet. This method fills the real value in
     * afterwards — that step was missing entirely, which is why every entry in
     * the history list read "Score: -%".
     *
     * getAllRecords() is ORDER BY id DESC, so index 0 is the row with the
     * highest id — the one we just inserted. That keeps this fix working with
     * the existing InsomniaDao; no DAO changes needed.
     */
    private void persistScore(float score) {
        try {
            InsomniaDao dao = AppDatabase.getInstance(this).insomniaDao();
            List<InsomniaRecord> all = dao.getAllRecords();
            if (all == null || all.isEmpty()) return;

            InsomniaRecord newest = all.get(0);          // newest row = today's entry
            newest.setInsomniaScore(String.format(Locale.US, "%.1f", score));
            dao.updateRecord(newest);

            Log.d("Room_Insomnia", "score " + score + " saved to row id=" + newest.getId());
        } catch (Exception e) {
            Log.e("Room_Insomnia", "could not save score: " + e.getMessage());
        }
    }

    /** Rebuilds the trend graph from every stored row (oldest -> newest). */
    private void loadTrends() {
        try {
            List<InsomniaRecord> all = AppDatabase.getInstance(this)
                    .insomniaDao().getAllRecords();          // DESC by id
            List<Float> sleepValues   = new ArrayList<>();
            List<Float> qualityValues = new ArrayList<>();
            List<Float> stressValues  = new ArrayList<>();

            for (int i = all.size() - 1; i >= 0; i--) {
                InsomniaRecord rec = all.get(i);
                sleepValues.add(parseSleepHours(rec.getSleepDuration()));
                qualityValues.add(parseToFloat(rec.getQuality(), 5f));
                stressValues.add(parseStress(rec.getStress()));
            }

            if (trendLineGraph != null) {
                trendLineGraph.setLiveTrendData(sleepValues, qualityValues, stressValues);
            }
        } catch (Exception e) {
            Log.e("Room_Insomnia", "could not load trends: " + e.getMessage());
        }
    }

    /**
     * Tells the user whether the assessment is finished or still collecting.
     *
     * Below 7 logged days the reading is shown but labelled PROVISIONAL rather
     * than extrapolated to a full week — one or two bad days is not insomnia,
     * and pretending a 3-day sample represents a week would overstate it.
     */
    private void showWindowNotice(Window w) {
        if (tvWindowNotice == null) return;

        if (w.isComplete()) {
            tvWindowNotice.setText("✓ Assessment complete — based on your last "
                    + WINDOW_DAYS + " logged days");
            tvWindowNotice.setTextColor(Color.parseColor("#A7F3D0"));
        } else {
            int left = w.daysRemaining();
            tvWindowNotice.setText("Assessment in progress — " + w.daysUsed + " of "
                    + WINDOW_DAYS + " days collected. Log " + left + " more day"
                    + (left == 1 ? "" : "s") + " for a complete reading.");
            tvWindowNotice.setTextColor(Color.parseColor("#FFE380"));
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  DISPLAY SCORE
    //  The gauge shows the model's insomnia probability directly (0..100).
    //  No point system, no blending — what the model outputs is what the user
    //  sees. calculateRuleScore() below is now used ONLY if the model fails to
    //  load, so the screen still shows something instead of a blank 0%.
    //  Delete that method and this fallback if you'd rather it fail loudly.
    // ══════════════════════════════════════════════════════════════
    private float buildDisplayScore(float modelProb, float ruleScore) {
        if (modelProb < 0f) return ruleScore;          // model unavailable — fallback only
        return Math.min(100f, Math.max(0f, modelProb * 100f));
    }

    // ══════════════════════════════════════════════════════════════
    //  FALLBACK RULE SCORE — 0..100 (higher = more disturbed sleep)
    //  Only reached when the ONNX model can't be loaded on the device.
    // ══════════════════════════════════════════════════════════════
    private float calculateRuleScore(float sleepHours, int quality, int stress,
                                     int caffeineMg, int screenMins, int workHours,
                                     String condition, float bmi) {
        float score = 0f;

        // 1. Sleep duration (max 25) — both too little and too much matter
        if      (sleepHours < 5.0f) score += 25f;
        else if (sleepHours < 6.0f) score += 20f;
        else if (sleepHours < 6.5f) score += 14f;
        else if (sleepHours < 7.0f) score += 8f;
        else if (sleepHours > 9.5f) score += 8f;
        else if (sleepHours > 9.0f) score += 5f;

        // 2. Self-rated sleep quality (max 22.5) — 1 worst .. 10 best
        score += (10 - Math.min(10, Math.max(1, quality))) * 2.5f;

        // 3. Stress level (max 20) — 0..10
        score += Math.min(10, Math.max(0, stress)) * 2.0f;

        // 4. Caffeine intake (max 12)
        if      (caffeineMg >= 400) score += 12f;
        else if (caffeineMg >= 250) score += 9f;
        else if (caffeineMg >= 150) score += 6f;
        else if (caffeineMg >= 80)  score += 3f;

        // 5. Screen time before bed (max 12)
        if      (screenMins >= 120) score += 12f;
        else if (screenMins >= 60)  score += 8f;
        else if (screenMins >= 30)  score += 5f;

        // 6. Work hours (max 8)
        if      (workHours >= 12) score += 8f;
        else if (workHours >= 10) score += 5f;
        else if (workHours >= 9)  score += 3f;

        // 7. Mental health condition (max 8)
        String c = condition.toUpperCase(Locale.US);
        if      (c.contains("ANXIETY"))    score += 8f;
        else if (c.contains("DEPRESSION")) score += 8f;
        else if (c.contains("PTSD"))       score += 7f;
        else if (c.contains("BIPOLAR"))    score += 6f;

        // 8. Small secondary contributor
        if (bmi >= 30f) score += 3f;

        return Math.min(100f, Math.max(0f, score));
    }

    // ══════════════════════════════════════════════════════════════
    //  UI
    // ══════════════════════════════════════════════════════════════
    private void updateStatusTexts(Window w) {
        int h = (int) w.avgSleep;
        int m = Math.round((w.avgSleep - h) * 60);
        statusSleep.setText("• Avg Sleep Duration: " + h + "h " + m + "m");
        statusQuality.setText(String.format(Locale.US, "• Avg Sleep Quality: %.1f/10", w.avgQuality));
        statusStress.setText(String.format(Locale.US, "• Avg Stress Level: %.1f/10", w.avgStress));
        statusCaffeine.setText("• Avg Caffeine: " + Math.round(w.avgCaffeine) + " mg");
        statusScreenTime.setText("• Avg Screen Time: " + Math.round(w.avgScreen) + " min");
        statusWorkHours.setText(String.format(Locale.US, "• Avg Work Hours: %.1f hrs", w.avgWork));
    }

    private void animateGauge(float score) {
        tvScoreValue.setText(String.format(Locale.US, "%.1f%%", score));

        if (halfCircleGauge != null) {
            ObjectAnimator anim = ObjectAnimator.ofFloat(
                    halfCircleGauge, "progress", 0f, score);
            anim.setDuration(1500);
            anim.setInterpolator(new DecelerateInterpolator());
            anim.start();
        }
    }

    private void animateMetricBars(Window w) {
        // Each bar shows how much that factor is disturbing sleep (higher = worse)
        int sleepProgress = 30;
        if      (w.avgSleep < 6.0f) sleepProgress = 100;
        else if (w.avgSleep < 7.0f) sleepProgress = 65;
        else if (w.avgSleep > 9.0f) sleepProgress = 65;

        int qualityProgress = 30;
        if      (w.avgQuality <= 3f) qualityProgress = 100;
        else if (w.avgQuality <= 6f) qualityProgress = 65;

        int stressProgress = 30;
        if      (w.avgStress >= 7f) stressProgress = 100;
        else if (w.avgStress >= 4f) stressProgress = 65;

        int caffeineProgress = 30;
        if      (w.avgCaffeine >= 250f) caffeineProgress = 100;
        else if (w.avgCaffeine >= 100f) caffeineProgress = 65;

        int screenProgress = 30;
        if      (w.avgScreen >= 120f) screenProgress = 100;
        else if (w.avgScreen >= 45f)  screenProgress = 65;

        int workProgress = 30;
        if      (w.avgWork >= 11f) workProgress = 100;
        else if (w.avgWork >= 9f)  workProgress = 65;

        animateBar(barSleep,      sleepProgress);
        animateBar(barQuality,    qualityProgress);
        animateBar(barStress,     stressProgress);
        animateBar(barCaffeine,   caffeineProgress);
        animateBar(barScreenTime, screenProgress);
        animateBar(barWorkHours,  workProgress);
    }

    private void animateBar(ProgressBar bar, int target) {
        if (bar != null) ObjectAnimator.ofInt(bar, "progress", 0, target).setDuration(1500).start();
    }

    /**
     * Live model output: the raw insomnia probability from the ONNX model,
     * computed over the 7-day averages. The gauge shows the same number, so
     * the two agree.
     */
    private void showModelOutput(float modelProb, Window w) {
        if (tvModelProbability == null) return;   // view not in the layout

        if (modelProb < 0f) {
            tvModelProbability.setText("Model unavailable — showing rule-based estimate");
            tvModelProbability.setTextColor(Color.parseColor("#9CA3AF"));
            return;
        }

        String band = InsomniaOnnxModel.riskBand(modelProb);
        tvModelProbability.setText(String.format(Locale.US,
                "Model: %.1f%% insomnia probability · %s  (%d-day avg%s)",
                modelProb * 100f, band, w.daysUsed,
                w.isComplete() ? "" : ", provisional"));

        switch (band) {
            case "HIGH":
                tvModelProbability.setTextColor(Color.parseColor("#FF8A8A"));
                break;
            case "MODERATE":
                tvModelProbability.setTextColor(Color.parseColor("#FFE380"));
                break;
            default:
                tvModelProbability.setTextColor(Color.parseColor("#A7F3D0"));
                break;
        }
    }

    /**
     * The verdict comes from the model when it is available (bands from
     * model_meta.json: LOW <0.40, MODERATE <0.70, HIGH >=0.70). If the model
     * could not load we fall back to the old rule-score thresholds.
     *
     * @param score     the blended value shown on the gauge (0..100)
     * @param modelProb model probability 0..1, or -1 when unavailable
     */
    private void updatePredictionBanner(float score, float modelProb, Window w) {
        String band;
        if (modelProb >= 0f) {
            band = InsomniaOnnxModel.riskBand(modelProb);           // HIGH / MODERATE / LOW
        } else {
            band = score >= 60f ? "HIGH" : score >= 30f ? "MODERATE" : "LOW";
        }

        String prefix = w.isComplete() ? "" : "Provisional — ";

        switch (band) {
            case "HIGH":
                tvSeverityLabel.setText(w.isComplete() ? "high severity" : "high (provisional)");
                tvTodayPrediction.setText(prefix + "Strong insomnia patterns detected. Consider speaking with a sleep specialist.");
                tvTodayPrediction.setTextColor(Color.parseColor("#FF8A8A"));
                break;
            case "MODERATE":
                tvSeverityLabel.setText(w.isComplete() ? "moderate severity" : "moderate (provisional)");
                tvTodayPrediction.setText(prefix + "Moderate sleep disturbance. Tightening your night routine should help.");
                tvTodayPrediction.setTextColor(Color.parseColor("#FFE380"));
                break;
            default:
                tvSeverityLabel.setText(w.isComplete() ? "low severity" : "low (provisional)");
                tvTodayPrediction.setText(prefix + "Low insomnia risk. Your sleep habits look healthy — keep it up!");
                tvTodayPrediction.setTextColor(Color.parseColor("#A7F3D0"));
                break;
        }
    }

    private void showSleepTipsDialog() {
        String tips =
                "• Keep a fixed sleep and wake time, even on weekends.\n\n" +
                        "• Stop caffeine at least 6 hours before bed.\n\n" +
                        "• Put screens away 30–60 minutes before sleeping.\n\n" +
                        "• Keep the room dark, quiet and slightly cool.\n\n" +
                        "• If you can't sleep after ~20 minutes, get up and do something calm, " +
                        "then return to bed when sleepy.\n\n" +
                        "• Save the bed for sleep — not work or scrolling.\n\n" +
                        "If poor sleep continues for several weeks, it's worth talking to a doctor.";

        new AlertDialog.Builder(this)
                .setTitle("Sleep Hygiene Tips")
                .setMessage(tips)
                .setPositiveButton("Got it", null)
                .show();
    }

    // ══════════════════════════════════════════════════════════════
    //  ROOM SAVE + TRENDS
    // ══════════════════════════════════════════════════════════════
    // ══════════════════════════════════════════════════════════════
    //  INSIGHTS
    // ══════════════════════════════════════════════════════════════
    private void setupDynamicInsights(Window w, String condition) {
        List<String> insightsList = new ArrayList<>();

        if (!w.isComplete()) {
            insightsList.add("Log " + w.daysRemaining() + " more day"
                    + (w.daysRemaining() == 1 ? "" : "s")
                    + " to complete this assessment. Insomnia is judged over weeks, "
                    + "not a single night — this reading is provisional until then.");
        }

        if (w.avgSleep < 6.0f) {
            insightsList.add("Your weekly average is under 6 hours. Try shifting bedtime 30 minutes earlier.");
        } else if (w.avgSleep > 9.0f) {
            insightsList.add("Very long average sleep can also signal disrupted rest. Watch how rested you feel on waking.");
        } else {
            insightsList.add("Your average sleep length is in a healthy range. Consistency matters as much as duration.");
        }

        if (w.avgQuality <= 4f) {
            insightsList.add("Low sleep quality across the week often means frequent awakenings. A cooler, darker room can help.");
        }

        if (w.dysfunctionDays >= 3) {
            insightsList.add("Daytime problems on " + w.dysfunctionDays + " of your last "
                    + w.daysUsed + " logged days. Daytime impact is what separates poor sleep "
                    + "from insomnia — worth raising with a doctor.");
        } else if (w.dysfunctionDays > 0) {
            insightsList.add("Daytime problems on " + w.dysfunctionDays + " of your last "
                    + w.daysUsed + " logged days. Keep tracking it.");
        }

        if (w.avgStress >= 7f) {
            insightsList.add("High average stress keeps the mind alert at night. A 10-minute wind-down routine can lower it.");
        } else if (w.avgStress >= 4f) {
            insightsList.add("Moderate stress detected. Journaling before bed helps offload racing thoughts.");
        }

        if (w.avgCaffeine >= 250f) {
            insightsList.add("Your average caffeine intake is high. Cutting the last cup can noticeably improve sleep onset.");
        } else if (w.avgCaffeine >= 150f) {
            insightsList.add("Moderate caffeine. Keep the last serving at least 6 hours before bedtime.");
        }

        if (w.avgScreen >= 60f) {
            insightsList.add("Long pre-bed screen time delays melatonin. Try a screen-free 30 minutes before sleeping.");
        }

        if (w.avgWork >= 10f) {
            insightsList.add("Long work hours shorten wind-down time. Protect a buffer between work and bed.");
        }

        String c = condition.toUpperCase(Locale.US);
        if (c.contains("ANXI")) {
            insightsList.add("Anxiety and insomnia feed each other. Breathing exercises at bedtime can break the loop.");
        } else if (c.contains("DEPRESS")) {
            insightsList.add("Sleep changes are closely tied to mood. Morning daylight helps steady your rhythm.");
        } else if (c.contains("PTSD")) {
            insightsList.add("Night-time hyperarousal is common with PTSD. A predictable bedtime ritual can help.");
        } else if (c.contains("BIPOLAR")) {
            insightsList.add("Stable sleep timing is especially protective — try to keep wake time fixed daily.");
        }

        if (insightsList.isEmpty()) {
            insightsList.add("Maintain consistent sleep cycles and continue tracking daily metrics.");
        }

        InsightsAdapter adapter = new InsightsAdapter(insightsList);
        vpRecommendations.setAdapter(adapter);

        vpRecommendations.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                sliderHandler.removeCallbacks(sliderRunnable);
                sliderHandler.postDelayed(sliderRunnable, 3000);
            }
        });
    }

    private final Runnable sliderRunnable = new Runnable() {
        @Override
        public void run() {
            int currentItem = vpRecommendations.getCurrentItem();
            int totalItems  = vpRecommendations.getAdapter() != null
                    ? vpRecommendations.getAdapter().getItemCount() : 0;
            if (currentItem < totalItems - 1) {
                vpRecommendations.setCurrentItem(currentItem + 1, true);
            } else {
                vpRecommendations.setCurrentItem(0, true);
            }
        }
    };

    private static class InsightsAdapter extends RecyclerView.Adapter<InsightsAdapter.ViewHolder> {
        private final List<String> dataList;

        InsightsAdapter(List<String> dataList) { this.dataList = dataList; }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_recommendation_card, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            holder.tvText.setText(dataList.get(position));
        }

        @Override
        public int getItemCount() { return dataList.size(); }

        static class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvText;
            ViewHolder(View itemView) {
                super(itemView);
                tvText = itemView.findViewById(R.id.tvRecommendationText);
            }
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  HELPERS
    // ══════════════════════════════════════════════════════════════
    private String prettify(String enumName) {
        if (enumName == null || enumName.isEmpty()) return "None";
        String lower = enumName.toLowerCase(Locale.US);
        return lower.substring(0, 1).toUpperCase(Locale.US) + lower.substring(1);
    }

    /** Parses "7h 30m" into 7.5 hours. */
    private float parseSleepHours(String s) {
        if (s == null || s.trim().isEmpty()) return 7f;
        try {
            s = s.trim();
            int hIdx = s.indexOf('h');
            if (hIdx > 0) {
                float hours = Float.parseFloat(s.substring(0, hIdx).trim());
                float mins = 0f;
                int mIdx = s.indexOf('m', hIdx);
                if (mIdx > hIdx) {
                    String mPart = s.substring(hIdx + 1, mIdx).trim();
                    if (!mPart.isEmpty()) mins = Float.parseFloat(mPart);
                }
                return hours + mins / 60f;
            }
            return Float.parseFloat(s.replace("hrs", "").trim());
        } catch (Exception e) {
            return 7f;
        }
    }

    /** Parses "Anxious · 5/10" or "5/10" into 5. */
    private float parseStress(String s) {
        if (s == null || s.isEmpty()) return 5f;
        try {
            int slash = s.indexOf('/');
            if (slash > 0) {
                String numPart = s.substring(0, slash).replaceAll("[^0-9]", " ").trim();
                String[] bits = numPart.split("\\s+");
                return Float.parseFloat(bits[bits.length - 1]);
            }
            return Float.parseFloat(s.trim());
        } catch (Exception e) {
            return 5f;
        }
    }

    private float parseToFloat(String val, float fallback) {
        try { return (val != null && !val.isEmpty()) ? Float.parseFloat(val.trim()) : fallback; }
        catch (NumberFormatException e) { return fallback; }
    }

    @Override
    protected void onPause() {
        super.onPause();
        sliderHandler.removeCallbacks(sliderRunnable);
    }

    @Override
    protected void onResume() {
        super.onResume();
        sliderHandler.postDelayed(sliderRunnable, 3000);
    }

    @Override
    protected void onDestroy() {
        sliderHandler.removeCallbacks(sliderRunnable);
        super.onDestroy();
    }
}