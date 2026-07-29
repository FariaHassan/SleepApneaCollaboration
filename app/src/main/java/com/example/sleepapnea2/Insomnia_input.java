package com.example.sleepapnea2;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

/**
 * Single-page insomnia input form — logs ONE DAY.
 *
 * The model works on 7-day averages, so each submission is stored as a row in
 * Room and insomnia_result averages the most recent seven days.
 *
 * Simple fields (quality of sleep, caffeine, screen time, work hours, daytime
 * dysfunction) are answered directly on this page.
 *
 * Complex fields (sleep duration, stress level, BMI, mental health
 * condition) are answered on their own animated screen: tapping the card
 * launches that screen, and the chosen value is merged back into this
 * form's state when the user returns.
 *
 * FIXED (insomnia pass):
 *  - The BMI round-trip used to read getFloatExtra("EXTRA_BMI") while
 *    BMICalculatorActivity only ever sent a String under "BMI_RESULT". Both
 *    sides now agree, and the shared constants below make a future drift
 *    impossible to compile.
 *  - "Open Tracker" used to lead nowhere useful because SleepDurationActivity
 *    never called setResult(). It does now, and this screen reads the value.
 *  - Results are validated before being accepted, so a missing extra can no
 *    longer silently write -1 into the form.
 */
public class Insomnia_input extends AppCompatActivity {

    // ---- form state ----
    // age was removed: it is not a feature of the 7-day model.
    private int    qualityOfSleep = 7;     // 1..10
    private boolean daytimeDysfunction = false;   // DSM-5 criterion B
    private int    caffeineMg     = 80;
    private int    screenTimeMins = 30;
    private int    workHours      = 8;

    private Integer sleepDurationMin = null; // filled after returning from its screen
    private Integer stressLevel      = null; // 0..10, filled after returning from StressActivity
    private String  stressMood       = null;
    private Double  bmi              = null;
    private String  mentalHealthCondition = null;

    // ---- views ----
    private TextView tvQualityValue, tvCaffeineValue, tvScreenTimeValue, tvWorkHoursValue;
    private TextView tvDysfunctionValue;
    private android.widget.Switch swDysfunction;
    private TextView tvSleepDurationValue, tvStressValue, tvBmiValue, tvMentalHealthValue;
    private CaffeineCupView caffeineCupView;

    // ---- launchers for the animated screens ----
    private ActivityResultLauncher<Intent> sleepDurationLauncher;
    private ActivityResultLauncher<Intent> stressLevelLauncher;
    private ActivityResultLauncher<Intent> bmiLauncher;
    private ActivityResultLauncher<Intent> mentalHealthLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_insomnia_input);

        registerLaunchers();
        bindSimpleFields();
        bindAnimatedCards();
        loadFixedValuesFromPrefs();
        bindAnalyzeButton();

        // Warm up the ONNX session off the UI thread so opening the result
        // screen doesn't pay the session-creation cost.
        new Thread(() -> InsomniaOnnxModel.get(getApplicationContext())).start();
    }

    private void registerLaunchers() {
        sleepDurationLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() != RESULT_OK || result.getData() == null) return;

                    int minutes = result.getData()
                            .getIntExtra(SleepDurationActivity.EXTRA_SLEEP_DURATION_MIN, -1);
                    if (minutes <= 0) return;          // nothing usable came back

                    sleepDurationMin = minutes;
                    setSleepDurationText(minutes);

                    getSharedPreferences("SleepPrefs", MODE_PRIVATE).edit()
                            .putFloat("GLOBAL_SLEEP_DURATION", minutes / 60f)
                            .apply();
                });

        stressLevelLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() != RESULT_OK || result.getData() == null) return;

                    Intent data = result.getData();
                    // StressActivity returns an int under its own qualified key
                    // (not a String under the plain "EXTRA_STRESS_LEVEL" key) -
                    // that mismatch was why nothing ever came back before.
                    int level = data.getIntExtra(StressActivity.EXTRA_STRESS_LEVEL, -1);
                    if (level < 0) return;

                    stressLevel = level;
                    stressMood = data.getStringExtra(StressActivity.EXTRA_STRESS_MOOD);
                    String moodLabel = (stressMood != null && !stressMood.isEmpty())
                            ? prettify(stressMood) + " · " : "";
                    tvStressValue.setText(moodLabel + stressLevel + "/10");
                });

        bmiLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() != RESULT_OK || result.getData() == null) return;

                    Intent data = result.getData();
                    float value = data.getFloatExtra(BMICalculatorActivity.EXTRA_BMI, 0f);

                    // Belt and braces: fall back to the legacy String key so an
                    // older build of the calculator still works.
                    if (value <= 0f) {
                        String legacy = data.getStringExtra(BMICalculatorActivity.BMI_RESULT);
                        if (legacy != null && !legacy.isEmpty()) {
                            try { value = Float.parseFloat(legacy.trim().replace(',', '.')); }
                            catch (NumberFormatException ignored) { }
                        }
                    }
                    if (value <= 0f) return;

                    bmi = (double) value;
                    tvBmiValue.setText(String.format(Locale.getDefault(), "%.1f", bmi));
                });

        mentalHealthLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() != RESULT_OK || result.getData() == null) return;

                    String mode = result.getData().getStringExtra(DisorderActivity.EXTRA_MODE);
                    if (mode == null || mode.isEmpty()) return;

                    mentalHealthCondition = mode;
                    tvMentalHealthValue.setText(prettify(mode));
                });
    }

    private void bindSimpleFields() {
        // ---- Daytime dysfunction (replaces the old Age slider) ----
        // DSM-5 criterion B: the sleep problem must cause daytime impairment.
        tvDysfunctionValue = findViewById(R.id.tvDysfunctionValue);
        swDysfunction = findViewById(R.id.swDysfunction);
        daytimeDysfunction = swDysfunction.isChecked();
        tvDysfunctionValue.setText(daytimeDysfunction ? "Yes" : "No");
        swDysfunction.setOnCheckedChangeListener((btn, checked) -> {
            daytimeDysfunction = checked;
            tvDysfunctionValue.setText(checked ? "Yes" : "No");
        });

        tvQualityValue = findViewById(R.id.tvQualityValue);
        SeekBar seekQuality = findViewById(R.id.seekQuality);
        String[] qualityLabels = {
                "Very poor", "Poor", "Below average", "Fair", "Somewhat good",
                "Good", "Quite good", "Very good", "Great", "Excellent"
        };
        // Sync BOTH the label and the field with the seekbar's XML default.
        // Previously only the label was synced, so the screen could show one
        // value while a different one was sent to the model.
        int qStart = Math.max(0, Math.min(qualityLabels.length - 1, seekQuality.getProgress()));
        qualityOfSleep = qStart + 1;
        tvQualityValue.setText(qualityOfSleep + " - " + qualityLabels[qStart]);

        Stepper qualityStepper = new Stepper(seekQuality,
                findViewById(R.id.btnQualityMinus), findViewById(R.id.btnQualityPlus), 1);
        seekQuality.setOnSeekBarChangeListener(onChange(v -> {
            int idx = Math.max(0, Math.min(qualityLabels.length - 1, v));
            qualityOfSleep = idx + 1;
            tvQualityValue.setText(qualityOfSleep + " - " + qualityLabels[idx]);
            qualityStepper.refresh();
        }));
        qualityStepper.attach();

        tvCaffeineValue = findViewById(R.id.tvCaffeineValue);
        caffeineCupView = findViewById(R.id.caffeineCupView);
        SeekBar seekCaffeine = findViewById(R.id.seekCaffeine);
        caffeineMg = seekCaffeine.getProgress();          // sync field with XML default
        tvCaffeineValue.setText(caffeineMg + " mg");

        Stepper caffeineStepper = new Stepper(seekCaffeine,
                findViewById(R.id.btnCaffeineMinus), findViewById(R.id.btnCaffeinePlus), STEP_CAFFEINE_MG);
        seekCaffeine.setOnSeekBarChangeListener(onChange(v -> {
            caffeineMg = v;
            tvCaffeineValue.setText(caffeineMg + " mg");
            caffeineCupView.setMg(caffeineMg);
            caffeineStepper.refresh();
        }));
        caffeineStepper.attach();
        caffeineCupView.post(() -> caffeineCupView.setMg(caffeineMg));

        tvScreenTimeValue = findViewById(R.id.tvScreenTimeValue);
        SeekBar seekScreenTime = findViewById(R.id.seekScreenTime);
        screenTimeMins = seekScreenTime.getProgress();          // sync field with XML default
        tvScreenTimeValue.setText(screenTimeMins + " min");

        Stepper screenStepper = new Stepper(seekScreenTime,
                findViewById(R.id.btnScreenTimeMinus), findViewById(R.id.btnScreenTimePlus), STEP_SCREEN_MIN);
        seekScreenTime.setOnSeekBarChangeListener(onChange(v -> {
            screenTimeMins = v;
            tvScreenTimeValue.setText(screenTimeMins + " min");
            screenStepper.refresh();
        }));
        screenStepper.attach();

        tvWorkHoursValue = findViewById(R.id.tvWorkHoursValue);
        SeekBar seekWorkHours = findViewById(R.id.seekWorkHours);
        workHours = seekWorkHours.getProgress();          // sync field with XML default
        tvWorkHoursValue.setText(workHours + " hrs");

        Stepper workStepper = new Stepper(seekWorkHours,
                findViewById(R.id.btnWorkHoursMinus), findViewById(R.id.btnWorkHoursPlus), 1);
        seekWorkHours.setOnSeekBarChangeListener(onChange(v -> {
            workHours = v;
            tvWorkHoursValue.setText(workHours + " hrs");
            workStepper.refresh();
        }));
        workStepper.attach();
    }

    private void bindAnimatedCards() {
        tvSleepDurationValue = findViewById(R.id.tvSleepDurationValue);
        tvStressValue        = findViewById(R.id.tvStressValue);
        tvBmiValue           = findViewById(R.id.tvBmiValue);
        tvMentalHealthValue  = findViewById(R.id.tvMentalHealthValue);

        LinearLayout cardSleepDuration = findViewById(R.id.cardSleepDuration);
        cardSleepDuration.setOnClickListener(v -> showSleepDurationEditDialog());

        LinearLayout cardStress = findViewById(R.id.cardStress);
        cardStress.setOnClickListener(v -> {
            Intent intent = new Intent(this, StressActivity.class);
            if (stressLevel != null) intent.putExtra(StressActivity.EXTRA_STRESS_LEVEL, (int) stressLevel);
            stressLevelLauncher.launch(intent);
        });

        LinearLayout cardBmi = findViewById(R.id.cardBmi);
        cardBmi.setOnClickListener(v -> showBmiEditDialog());

        LinearLayout cardMentalHealth = findViewById(R.id.cardMentalHealth);
        cardMentalHealth.setOnClickListener(v -> {
            Intent intent = new Intent(this, DisorderActivity.class);
            if (mentalHealthCondition != null) intent.putExtra(DisorderActivity.EXTRA_MODE, mentalHealthCondition);
            mentalHealthLauncher.launch(intent);
        });
    }

    /**
     * BMI and sleep duration are already fixed earlier in the app flow
     * (BMICalculatorActivity / SleepDurationActivity).
     * Pull those saved values in here instead of leaving the defaults, so the
     * user doesn't have to re-enter something they already gave us.
     */
    private void loadFixedValuesFromPrefs() {
        SharedPreferences userPrefs  = getSharedPreferences("UserPrefs", MODE_PRIVATE);
        SharedPreferences sleepPrefs = getSharedPreferences("SleepPrefs", MODE_PRIVATE);

        // ---- BMI ----
        String savedBmiStr = userPrefs.getString("SAVED_BMI", null);
        if (savedBmiStr != null && !savedBmiStr.isEmpty()) {
            try {
                bmi = Double.parseDouble(savedBmiStr.trim().replace(',', '.'));
                tvBmiValue.setText(String.format(Locale.getDefault(), "%.1f", bmi));
            } catch (NumberFormatException ignored) { }
        }

        // ---- Sleep duration (stored in hours by SleepDurationActivity) ----
        float savedSleepHours = sleepPrefs.getFloat("GLOBAL_SLEEP_DURATION", 0f);
        if (savedSleepHours > 0f) {
            sleepDurationMin = Math.round(savedSleepHours * 60);
            setSleepDurationText(sleepDurationMin);
        }
    }

    private void bindAnalyzeButton() {
        Button btnAnalyze = findViewById(R.id.btnAnalyze);
        btnAnalyze.setOnClickListener(v -> {
            if (sleepDurationMin == null || sleepDurationMin <= 0
                    || stressLevel == null || stressLevel < 0
                    || bmi == null || bmi <= 0
                    || mentalHealthCondition == null || mentalHealthCondition.isEmpty()) {
                Toast.makeText(this, "Please fill in every field to continue", Toast.LENGTH_SHORT).show();
                return;
            }

            // Hand everything to the result screen — it computes the score,
            // saves the record to Room and shows the analysis.
            Intent intent = new Intent(this, insomnia_result.class);
            intent.putExtra(insomnia_result.PARAM_SLEEP_MIN,    (int) sleepDurationMin);
            intent.putExtra(insomnia_result.PARAM_QUALITY,      qualityOfSleep);
            intent.putExtra(insomnia_result.PARAM_STRESS,       (int) stressLevel);
            intent.putExtra(insomnia_result.PARAM_STRESS_MOOD,  stressMood);
            intent.putExtra(insomnia_result.PARAM_BMI,          bmi.floatValue());
            intent.putExtra(insomnia_result.PARAM_CAFFEINE,     caffeineMg);
            intent.putExtra(insomnia_result.PARAM_SCREENTIME,   screenTimeMins);
            intent.putExtra(insomnia_result.PARAM_WORKHOURS,    workHours);
            intent.putExtra(insomnia_result.PARAM_DYSFUNCTION,  daytimeDysfunction);
            intent.putExtra(insomnia_result.PARAM_CONDITION,    mentalHealthCondition);
            startActivity(intent);
        });
    }

    // ══════════════════════════════════════════════════════════════
    //  INLINE EDIT DIALOGS
    //  Sleep duration and BMI are auto-filled from what the user already
    //  entered elsewhere in the app. Tapping the card lets them correct the
    //  value right here, or jump to the full screen if they'd rather redo it
    //  properly. Edited values are written back to SharedPreferences so the
    //  rest of the app stays in sync.
    // ══════════════════════════════════════════════════════════════

    private void showSleepDurationEditDialog() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(50, 30, 50, 10);

        final EditText etHours = new EditText(this);
        etHours.setHint("Hours");
        etHours.setInputType(InputType.TYPE_CLASS_NUMBER);
        etHours.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final EditText etMins = new EditText(this);
        etMins.setHint("Minutes");
        etMins.setInputType(InputType.TYPE_CLASS_NUMBER);
        etMins.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if (sleepDurationMin != null && sleepDurationMin > 0) {
            etHours.setText(String.valueOf(sleepDurationMin / 60));
            etMins.setText(String.valueOf(sleepDurationMin % 60));
        }

        row.addView(etHours);
        row.addView(etMins);

        new android.app.AlertDialog.Builder(this)
                .setTitle("Sleep Duration")
                .setMessage("Auto-filled from your sleep tracker. You can adjust it here.")
                .setView(row)
                .setPositiveButton("Save", (d, w) -> {
                    int h = parseIntSafe(etHours.getText().toString(), 0);
                    int m = parseIntSafe(etMins.getText().toString(), 0);
                    int total = h * 60 + m;

                    if (total <= 0) {
                        Toast.makeText(this, "Please enter a valid sleep duration", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (total > 24 * 60) {
                        Toast.makeText(this, "Sleep duration can't be more than 24 hours", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    sleepDurationMin = total;
                    setSleepDurationText(total);

                    // Keep the rest of the app in sync (stored in hours)
                    getSharedPreferences("SleepPrefs", MODE_PRIVATE).edit()
                            .putFloat("GLOBAL_SLEEP_DURATION", total / 60f)
                            .apply();
                })
                .setNeutralButton("Open Tracker", (d, w) -> {
                    Intent intent = new Intent(this, SleepDurationActivity.class);
                    if (sleepDurationMin != null && sleepDurationMin > 0) {
                        intent.putExtra(SleepDurationActivity.EXTRA_SLEEP_DURATION_MIN,
                                (int) sleepDurationMin);
                    }
                    sleepDurationLauncher.launch(intent);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showBmiEditDialog() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(50, 30, 50, 10);

        final EditText etBmi = new EditText(this);
        etBmi.setHint("BMI (e.g. 22.5)");
        etBmi.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (bmi != null) etBmi.setText(String.format(Locale.getDefault(), "%.1f", bmi));
        wrap.addView(etBmi);

        new android.app.AlertDialog.Builder(this)
                .setTitle("BMI")
                .setMessage("Auto-filled from your profile. You can adjust it here.")
                .setView(wrap)
                .setPositiveButton("Save", (d, w) -> {
                    String raw = etBmi.getText().toString().trim().replace(',', '.');
                    float value;
                    try {
                        value = Float.parseFloat(raw);
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Please enter a valid number", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (value < 10f || value > 60f) {
                        Toast.makeText(this, "BMI should be between 10 and 60", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    bmi = (double) value;
                    tvBmiValue.setText(String.format(Locale.getDefault(), "%.1f", bmi));

                    // Keep the rest of the app in sync
                    getSharedPreferences("UserPrefs", MODE_PRIVATE).edit()
                            .putString("SAVED_BMI", String.format(Locale.US, "%.1f", value))
                            .apply();
                })
                .setNeutralButton("Calculator", (d, w) -> {
                    Intent intent = new Intent(this, BMICalculatorActivity.class);
                    if (bmi != null) {
                        intent.putExtra(BMICalculatorActivity.EXTRA_BMI, bmi.floatValue());
                    }
                    bmiLauncher.launch(intent);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ══════════════════════════════════════════════════════════════
    //  HELPERS
    // ══════════════════════════════════════════════════════════════

    private void setSleepDurationText(int totalMinutes) {
        tvSleepDurationValue.setText((totalMinutes / 60) + "h " + (totalMinutes % 60) + "m");
    }

    private int parseIntSafe(String s, int fallback) {
        try { return Integer.parseInt(s.trim()); }
        catch (Exception e) { return fallback; }
    }

    private String prettify(String enumName) {
        if (enumName == null || enumName.isEmpty()) return "";
        String lower = enumName.toLowerCase(Locale.US);
        return lower.substring(0, 1).toUpperCase(Locale.US) + lower.substring(1);
    }

    /** Small helper so every SeekBar doesn't need the two unused override methods spelled out. */
    private SeekBar.OnSeekBarChangeListener onChange(java.util.function.IntConsumer onProgress) {
        return new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                onProgress.accept(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        };
    }

    // ══════════════════════════════════════════════════════════════
    //  SLIDER STEP BUTTONS
    //  Dragging a slider to an exact value is fiddly, so every slider has a
    //  round − / + button on each side. Tap for one step, press and hold to
    //  run through the range.
    // ══════════════════════════════════════════════════════════════

    /** How far one tap moves each slider. Quality and work hours move by 1. */
    private static final int STEP_CAFFEINE_MG = 10;
    private static final int STEP_SCREEN_MIN  = 5;

    /** Milliseconds between repeats while a step button is held down. */
    private static final long REPEAT_INTERVAL_MS = 70L;

    /**
     * Connects a − / + button pair to a SeekBar.
     *
     * The buttons call setProgress(), which fires the SeekBar's existing
     * onProgressChanged listener — so the form field and the value label are
     * updated by the same code that handles dragging. Nothing is duplicated,
     * and there is no way for a button and a drag to disagree.
     *
     * Both buttons are null-safe: if the layout hasn't been updated with the
     * button views yet, the sliders simply keep working on their own.
     */
    private static final class Stepper {

        private final SeekBar bar;
        private final View minus, plus;
        private final int step;

        private final Handler handler = new Handler(Looper.getMainLooper());
        private Runnable repeater;

        Stepper(SeekBar bar, View minus, View plus, int step) {
            this.bar = bar;
            this.minus = minus;
            this.plus = plus;
            this.step = step;
        }

        @SuppressLint("ClickableViewAccessibility")
        void attach() {
            if (bar == null || minus == null || plus == null) return;

            minus.setOnClickListener(v -> nudge(-step));
            plus.setOnClickListener(v -> nudge(step));

            // Press and hold to keep stepping — caffeine spans 0..400 mg, which
            // would otherwise be forty separate taps.
            minus.setOnLongClickListener(v -> { startRepeat(-step); return true; });
            plus.setOnLongClickListener(v -> { startRepeat(step); return true; });

            // Returning false leaves the normal click handling intact; this is
            // only here to stop the repeat when the finger lifts.
            View.OnTouchListener release = (v, event) -> {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    stopRepeat();
                }
                return false;
            };
            minus.setOnTouchListener(release);
            plus.setOnTouchListener(release);

            refresh();
        }

        /** Greys out whichever button can no longer do anything. */
        void refresh() {
            if (bar == null || minus == null || plus == null) return;

            boolean canDecrease = bar.getProgress() > 0;
            boolean canIncrease = bar.getProgress() < bar.getMax();

            minus.setEnabled(canDecrease);
            plus.setEnabled(canIncrease);
            minus.setAlpha(canDecrease ? 1f : 0.4f);
            plus.setAlpha(canIncrease ? 1f : 0.4f);
        }

        /** @return true if the slider actually moved. */
        private boolean nudge(int delta) {
            int current = bar.getProgress();
            int next = Math.max(0, Math.min(bar.getMax(), current + delta));
            if (next == current) return false;

            bar.setProgress(next);   // triggers onProgressChanged -> field + label
            return true;
        }

        private void startRepeat(int delta) {
            stopRepeat();
            repeater = new Runnable() {
                @Override public void run() {
                    if (!nudge(delta)) {      // reached the end of the range
                        stopRepeat();
                        return;
                    }
                    handler.postDelayed(this, REPEAT_INTERVAL_MS);
                }
            };
            handler.post(repeater);
        }

        private void stopRepeat() {
            if (repeater != null) {
                handler.removeCallbacks(repeater);
                repeater = null;
            }
        }
    }
}