package com.example.sleepapnea2;

import android.animation.ObjectAnimator;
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
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

// ================= ONNX RUNTIME (TFLite er bodole) =================
// build.gradle e lagbe:  implementation("com.microsoft.onnxruntime:onnxruntime-android:1.19.0")
// TFLite dependency ar lagbe na, remove kore dite paro.
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class sleep_apnea_result extends AppCompatActivity {

    private HalfCircleGaugeView halfCircleGauge;
    private TrendLineGraphView trendLineGraph;

    private TextView tvScoreValue, tvTodayPrediction, tvModelConfidence;
    private TextView statusBmi, statusBp, statusSleep, statusHeartRate, statusSteps;
    private ProgressBar barBmi, barBp, barSleep, barHeartRate, barSteps;

    private Button btnHistory, btnSnoreMore;

    private ViewPager2 vpRecommendations;
    private Handler sliderHandler = new Handler();

    // ===== ONNX model objects =====
    private OrtEnvironment ortEnv;
    private OrtSession ortSession;

    // assets/ folder e ei file ta thakte hobe (Colab Cell 9 theke download kora)
    private static final String MODEL_FILE = "sleep_apnea_model.onnx";
    // model_metadata.json onujayi input name
    private static final String INPUT_NAME = "input";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_sleep_apnea_result);

        halfCircleGauge = findViewById(R.id.halfCircleGauge);
        trendLineGraph  = findViewById(R.id.trendLineGraph);
        tvScoreValue    = findViewById(R.id.tvScoreValue);
        tvTodayPrediction = findViewById(R.id.tvTodayPrediction);
       // tvModelConfidence = findViewById(R.id.tvModelConfidence);
        statusBmi       = findViewById(R.id.statusBmi);
        statusBp        = findViewById(R.id.statusBp);
        statusSleep     = findViewById(R.id.statusSleep);
        statusHeartRate = findViewById(R.id.statusHeartRate);
        statusSteps     = findViewById(R.id.statusSteps);
        barBmi          = findViewById(R.id.barBmi);
        barBp           = findViewById(R.id.barBp);
        barSleep        = findViewById(R.id.barSleep);
        barHeartRate    = findViewById(R.id.barHeartRate);
        barSteps        = findViewById(R.id.barSteps);
        vpRecommendations = findViewById(R.id.vpRecommendations);
        btnHistory      = findViewById(R.id.btnHistory);
        btnSnoreMore    = findViewById(R.id.btnSnoreMore);

        btnSnoreMore.setOnClickListener(v -> {
            Intent intent = new Intent(sleep_apnea_result.this, SnoringActivity.class);
            startActivity(intent);
        });

        // ================= 1) ONNX MODEL LOAD (assets theke) =================
        try {
            ortEnv = OrtEnvironment.getEnvironment();
            byte[] modelBytes = readAssetBytes(MODEL_FILE);
            ortSession = ortEnv.createSession(modelBytes, new OrtSession.SessionOptions());
            Log.d("ONNX_Debug", "ONNX model loaded successfully from assets.");
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Model Load Failed! Check assets/" + MODEL_FILE, Toast.LENGTH_LONG).show();
        }

        // ================= 2) USER INPUT COLLECT =================
        Intent intent = getIntent();
        String bpStr    = intent.getStringExtra("PARAM_BP");
        String stepsStr = intent.getStringExtra("PARAM_STEPS");
        String heartStr = intent.getStringExtra("PARAM_HEART");
        String sleepStr = intent.getStringExtra("PARAM_SLEEP");

        // BMI: PARAM_BMI -> BMI_RESULT -> SharedPreferences (ei order e khoje)
        String bmiStr = intent.getStringExtra("PARAM_BMI");
        if (bmiStr == null || bmiStr.isEmpty()) {
            bmiStr = intent.getStringExtra("BMI_RESULT");
        }
        if (bmiStr == null || bmiStr.isEmpty()) {
            bmiStr = getSharedPreferences("UserPrefs", MODE_PRIVATE)
                    .getString("SAVED_BMI", "22.0");
        }
        Log.d("BMI_DEBUG", "bmiStr received = " + bmiStr);

        // User er normal numeric input (jemon BMI 22.5, steps 6000, sleep 7.5)
        // BMI: numeric ("22.5") BA text category ("Normal"/"Overweight"/"Obese") — dui tai kaj kore
        float rawBmi = parseBmiSmart(bmiStr);
        float steps         = parseToFloat(stepsStr, 6000f);
        float heartRate     = parseToFloat(heartStr, 72f);
        float sleepDuration = parseToFloat(sleepStr, 7.0f);

        float systolic  = 120f;
        float diastolic = 80f;
        if (bpStr != null && bpStr.contains("/")) {
            systolic  = parseToFloat(bpStr.split("/")[0], 120f);
            diastolic = parseToFloat(bpStr.split("/")[1], 80f);
        }

        // Status text gulo
        if (statusBmi != null)       statusBmi.setText("BMI: " + String.format(java.util.Locale.US, "%.1f", rawBmi));
        if (statusBp != null)        statusBp.setText("Blood Pressure: " + (bpStr != null ? bpStr : (int) systolic + "/" + (int) diastolic));
        if (statusSleep != null)     statusSleep.setText("Sleep Duration: " + sleepDuration + " hrs");
        if (statusHeartRate != null) statusHeartRate.setText("Heart Rate: " + (int) heartRate + " BPM");
        if (statusSteps != null)     statusSteps.setText("Daily Steps: " + (int) steps);

        // ================= 3) AUTO ENCODING (model er training er sathe exact match) =================
        // Dataset e: Normal=0, Overweight=1, Obese=2
        // WHO/standard BMI cutoff: <25 Normal, 25-29.9 Overweight, >=30 Obese
        // User numeric BMI dibe (jemon 22.5), code nije encode kore nibe:
        float bmiEncoded;
        if (rawBmi >= 30.0f)      bmiEncoded = 2.0f;  // Obese
        else if (rawBmi >= 25.0f) bmiEncoded = 1.0f;  // Overweight
        else                      bmiEncoded = 0.0f;  // Normal (underweight-o Normal group e jabe)

        Log.d("BMI_DEBUG", "rawBmi=" + rawBmi + " -> bmiEncoded=" + bmiEncoded);

        // ================= 4) MODEL INPUT BANANO =================
        // model_metadata.json er feature_order EXACT ei order:
        //   [Systolic, Diastolic, BMI_encoded, Daily Steps, Sleep Duration, Heart Rate]
        // - Kono scaling/normalization NAI (training e chilo na, tai ekhaneo nai)
        // - Steps RAW jabe (category banano jabe NA)
        // - Shob float32
        float[][] inputFeatures = new float[][]{{
                systolic,        // 1. Systolic       (e.g. 120)
                diastolic,       // 2. Diastolic      (e.g. 80)
                bmiEncoded,      // 3. BMI_encoded    (0/1/2 - auto encoded)
                steps,           // 4. Daily Steps    (RAW, e.g. 6000)
                sleepDuration,   // 5. Sleep Duration (e.g. 7.5)
                heartRate        // 6. Heart Rate     (e.g. 72)
        }};

        Log.d("MODEL_INPUT", "sys=" + systolic + " dia=" + diastolic
                + " bmiEnc=" + bmiEncoded + " steps=" + steps
                + " sleep=" + sleepDuration + " heart=" + heartRate);

        // ================= 5) ONNX INFERENCE =================
        // Model output (zipmap=False):
        //   output[0] = "label"         -> long[1]      (0 = No Apnea, 1 = Apnea)
        //   output[1] = "probabilities" -> float[1][2]  ([no_apnea_prob, apnea_prob])
        float apneaProbability = 0.0f;

        if (ortSession != null) {
            try (OnnxTensor inputTensor = OnnxTensor.createTensor(ortEnv, inputFeatures);
                 OrtSession.Result result = ortSession.run(
                         Collections.singletonMap(INPUT_NAME, inputTensor))) {

                float[][] probabilities = (float[][]) result.get("probabilities").get().getValue();
                apneaProbability = probabilities[0][1];  // index 1 = Apnea probability

                long[] labels = (long[]) result.get("label").get().getValue();
                Log.d("MODEL_OUTPUT", "label=" + labels[0]
                        + " apneaProbability=" + apneaProbability);

            } catch (Exception e) {
                Log.e("ONNX_Debug", "Inference failed: " + e.getMessage());
                Toast.makeText(this, "Prediction failed!", Toast.LENGTH_SHORT).show();
            }
        }

        // ================= 6) UI UPDATE =================
        // Model er EXACT live RAW apnea probability % dekhano hocche (kono cap/adjust NAI)
        float percentageValue = apneaProbability * 100f;
        tvScoreValue.setText(String.format(java.util.Locale.US, "%.1f%%", percentageValue));

        // ---- MODEL CONFIDENCE ----
        // Binary model: dui class prob jog kore 1 -> p(no_apnea) = 1 - p(apnea).
        // Confidence = model jei class predict korche tar probability = boro-tar ta.
        // (notebook Cell 20 er "Model confidence" = max(proba) — thik eki jinis, 50%-100%)
        float modelConfidence   = Math.max(apneaProbability, 1f - apneaProbability);
        float confidencePercent = modelConfidence * 100f;
        if (tvModelConfidence != null) {
            tvModelConfidence.setText(String.format(java.util.Locale.US,
                    "Model Confidence: %.1f%%", confidencePercent));
        }

        if (halfCircleGauge != null) {
            ObjectAnimator progressAnimator = ObjectAnimator.ofFloat(
                    halfCircleGauge, "progress", 0f, percentageValue);
            progressAnimator.setDuration(1500);
            progressAnimator.setInterpolator(new DecelerateInterpolator());
            progressAnimator.start();
        }

        // Metrics Status Bars
        int bmiProgress = 30;
        if (rawBmi >= 30.0f)      bmiProgress = 100;
        else if (rawBmi >= 25.0f) bmiProgress = 65;

        int bpProgress = 30;
        if (systolic >= 140f)      bpProgress = 100;
        else if (systolic >= 120f) bpProgress = 65;

        int sleepProgress = 65;
        if (sleepDuration < 6.5f)      sleepProgress = 30;
        else if (sleepDuration > 9.0f) sleepProgress = 100;

        int heartProgress = 65;
        if (heartRate < 60f)      heartProgress = 30;
        else if (heartRate > 80f) heartProgress = 100;

        int stepsProgress = 100;
        if (steps <= 4000f)      stepsProgress = 30;
        else if (steps <= 8000f) stepsProgress = 65;

        if (barBmi != null)       ObjectAnimator.ofInt(barBmi,       "progress", 0, bmiProgress).setDuration(1500).start();
        if (barBp != null)        ObjectAnimator.ofInt(barBp,        "progress", 0, bpProgress).setDuration(1500).start();
        if (barSleep != null)     ObjectAnimator.ofInt(barSleep,     "progress", 0, sleepProgress).setDuration(1500).start();
        if (barHeartRate != null) ObjectAnimator.ofInt(barHeartRate, "progress", 0, heartProgress).setDuration(1500).start();
        if (barSteps != null)     ObjectAnimator.ofInt(barSteps,     "progress", 0, stepsProgress).setDuration(1500).start();

        // ================= 7) RISK LABEL =================
        // Pipeline model er sathe HUBUHU SAME: risk label ta model er RAW apnea
        // probability theke-i asche. BMI cap / point / adjustment kichui NAI —
        // ja model dibe thik shetai dekhabe.
        // Risk bands (borderline fix): LOW < 40%, MODERATE 40-65%, HIGH >= 66%
        //   HIGH     : prob >= 0.66  (66-100%)
        //   MODERATE : 0.40 <= prob < 0.66  (40-65%)  <-- borderline
        //   LOW      : prob < 0.40   (under 40%)
        // NOTE: 30-40% ke LOW dhora hocche (gap na rakhar jonno). Chaile 0.40f
        //       ke 0.30f banao -> tokhon MODERATE 30% theke shuru hobe.
        if (apneaProbability >= 0.66f) {
            tvTodayPrediction.setText("Sleep Apnea Detected (High Risk)! Please consult a specialist.");
            tvTodayPrediction.setTextColor(Color.parseColor("#FF8A8A"));
        } else if (apneaProbability >= 0.40f) {
            tvTodayPrediction.setText("Borderline/Moderate risk patterns detected. Track sleep positions.");
            tvTodayPrediction.setTextColor(Color.parseColor("#FFE380"));
        } else {
            tvTodayPrediction.setText("No Sleep Apnea Detected (Low Risk). Sleep well!");
            tvTodayPrediction.setTextColor(Color.parseColor("#A7F3D0"));
        }

        setupDynamicInsights(steps, sleepDuration, rawBmi);

        try {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(
                    "dd MMM yyyy, hh:mm a", java.util.Locale.getDefault());
            String currentDateAndTime = sdf.format(new java.util.Date());

            AppDatabase db = AppDatabase.getInstance(this);

            HistoryRecord newRecord = new HistoryRecord(
                    currentDateAndTime,
                    String.format(java.util.Locale.US, "%.1f", rawBmi),
                    bpStr    != null ? bpStr    : "120/80",
                    sleepStr != null ? sleepStr : "0.0",
                    heartStr != null ? heartStr : "72",
                    stepsStr != null ? stepsStr : "0",
                    // History te o exact RAW probability % save hocche
                    String.format(java.util.Locale.US, "%.1f", apneaProbability * 100f)
            );
            db.historyDao().insertRecord(newRecord);

            List<HistoryRecord> allSavedRecords = db.historyDao().getAllRecords();
            List<Float> sleepValues = new ArrayList<>();
            List<Float> stepsValues = new ArrayList<>();
            List<Float> heartValues = new ArrayList<>();

            for (int i = allSavedRecords.size() - 1; i >= 0; i--) {
                HistoryRecord rec = allSavedRecords.get(i);
                sleepValues.add(parseToFloat(rec.getSleepDuration(), 7.0f));
                stepsValues.add(parseToFloat(rec.getSteps(), 6000f));
                heartValues.add(parseToFloat(rec.getHeartRate(), 72f));
            }

            if (trendLineGraph != null) {
                trendLineGraph.setLiveTrendData(sleepValues, stepsValues, heartValues);
            }

        } catch (Exception e) {
            Log.e("Room_History", "Error syncing data with Trend View: " + e.getMessage());
        }

        if (btnHistory != null) {
            btnHistory.setOnClickListener(v -> {
                Intent historyIntent = new Intent(sleep_apnea_result.this, HistoryActivity.class);
                startActivity(historyIntent);
            });
        }
    }

    private void setupDynamicInsights(float steps, float sleepDuration, float bmi) {
        List<String> insightsList = new ArrayList<>();

        if (steps > 8000) {
            insightsList.add("Your sleep improves when you walk more. Excellent walking activity today!");
        } else {
            insightsList.add("Daily walking improves breathing stability. Try increasing your steps.");
        }

        if (sleepDuration < 6.0f) {
            insightsList.add("Late sleep reduces recovery quality. Aim for at least 7 hours tonight.");
            insightsList.add("Low sleep triggers more snoring events and frequent airway closures.");
        }

        if (sleepDuration < 6.5f && bmi >= 25.0f) {
            insightsList.add("Low sleep + high BMI increases risk parameters significantly.");
        }

        if (bmi >= 30.0f) {
            insightsList.add("Snoring increases when BMI > 30. Reducing weight may reduce snoring frequency.");
            insightsList.add("Frequent snoring detected indicates possible airway obstruction pattern.");
        } else if (bmi >= 25.0f) {
            insightsList.add("Weight management and sleeping on your side helps reduce mild airway stress.");
        }

        if (sleepDuration < 6.5f) {
            insightsList.add("Snoring patterns typically increase on low sleep nights. Avoid exhaustion.");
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

    // Assets theke ONNX model er byte gulo pora
    private byte[] readAssetBytes(String fileName) throws IOException {
        try (InputStream is = getAssets().open(fileName);
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[8192];
            int n;
            while ((n = is.read(chunk)) != -1) {
                buffer.write(chunk, 0, n);
            }
            return buffer.toByteArray();
        }
    }

    // BMI input smart parse:
    //  - numeric hole ("22.5") -> directly use
    //  - text category hole ("Normal"/"Overweight"/"Obese") -> group er representative BMI
    //    (encoding thik e hobe: Normal->0, Overweight->1, Obese->2)
    private float parseBmiSmart(String val) {
        if (val == null || val.trim().isEmpty()) return 22.0f;
        String s = val.trim().replace(',', '.');
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException ignored) {
            String lower = s.toLowerCase(java.util.Locale.US);
            if (lower.contains("obese") || lower.contains("obesity")) return 32.0f;  // -> encoded 2
            if (lower.contains("overweight"))                          return 27.5f; // -> encoded 1
            if (lower.contains("normal") || lower.contains("under"))   return 22.0f; // -> encoded 0
            return 22.0f; // unknown text -> safe default
        }
    }

    private float parseToFloat(String val, float fallback) {
        try { return (val != null && !val.isEmpty()) ? Float.parseFloat(val.trim()) : fallback; }
        catch (NumberFormatException e) { return fallback; }
    }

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
        // ONNX resources close
        try {
            if (ortSession != null) ortSession.close();
            if (ortEnv != null) ortEnv.close();
        } catch (Exception e) {
            Log.e("ONNX_Debug", "Error closing ONNX session: " + e.getMessage());
        }
        sliderHandler.removeCallbacks(sliderRunnable);
        super.onDestroy();
    }
}