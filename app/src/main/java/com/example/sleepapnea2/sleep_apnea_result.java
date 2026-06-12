package com.example.sleepapnea2;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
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

import org.json.JSONArray;
import org.json.JSONObject;
import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;

public class sleep_apnea_result extends AppCompatActivity {

    private HalfCircleGaugeView halfCircleGauge;
    private TrendLineGraphView trendLineGraph;

    private TextView tvScoreValue, tvTodayPrediction;
    private TextView statusBmi, statusBp, statusSleep, statusHeartRate, statusSteps;
    private ProgressBar barBmi, barBp, barSleep, barHeartRate, barSteps;

    private Button btnHistory, btnSnoreMore;

    // ViewPager2 এবং অটো-সোয়াইপ হ্যান্ডলার ডিক্লেয়ারেশন
    private ViewPager2 vpRecommendations;
    private Handler sliderHandler = new Handler();

    private Interpreter tflite;

    // ✅ FIX 1: Correct model filename matching your downloaded file
    private final String MODEL_FILE = "sleep_apnea_quantized.tflite";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_sleep_apnea_result);

        // UI View Binding Pipeline
        halfCircleGauge = findViewById(R.id.halfCircleGauge);
        trendLineGraph = findViewById(R.id.trendLineGraph);

        tvScoreValue = findViewById(R.id.tvScoreValue);
        tvTodayPrediction = findViewById(R.id.tvTodayPrediction);

        statusBmi = findViewById(R.id.statusBmi);
        statusBp = findViewById(R.id.statusBp);
        statusSleep = findViewById(R.id.statusSleep);
        statusHeartRate = findViewById(R.id.statusHeartRate);
        statusSteps = findViewById(R.id.statusSteps);

        barBmi = findViewById(R.id.barBmi);
        barBp = findViewById(R.id.barBp);
        barSleep = findViewById(R.id.barSleep);
        barHeartRate = findViewById(R.id.barHeartRate);
        barSteps = findViewById(R.id.barSteps);

        vpRecommendations = findViewById(R.id.vpRecommendations);
        btnHistory = findViewById(R.id.btnHistory);
        btnSnoreMore = findViewById(R.id.btnSnoreMore);

        btnSnoreMore.setOnClickListener(v -> {
            Intent intent = new Intent(sleep_apnea_result.this, SnoringActivity.class);
            startActivity(intent);
        });


        // Core Model Loader Execution
        try {
            tflite = new Interpreter(loadModelFile());
            Log.d("TFLite_Debug", "Model mapped successfully via Assets.");
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Model Load Failed!", Toast.LENGTH_LONG).show();
        }

        // Fetching Bundles from apnea_input Intent
        Intent intent = getIntent();
        String bmiStr   = intent.getStringExtra("PARAM_BMI");
        String bpStr    = intent.getStringExtra("PARAM_BP");
        String stepsStr = intent.getStringExtra("PARAM_STEPS");
        String heartStr = intent.getStringExtra("PARAM_HEART");
        String sleepStr = intent.getStringExtra("PARAM_SLEEP");

        float rawBmi       = parseToFloat(bmiStr, 22.0f);
        float steps        = parseToFloat(stepsStr, 6000f);
        float heartRate    = parseToFloat(heartStr, 72f);
        float sleepDuration= parseToFloat(sleepStr, 7.0f);

        // ✅ FIX 2: Parse BOTH systolic and diastolic from Blood Pressure string
        float systolic  = 120f;
        float diastolic = 80f;
        if (bpStr != null && bpStr.contains("/")) {
            systolic  = parseToFloat(bpStr.split("/")[0], 120f);
            diastolic = parseToFloat(bpStr.split("/")[1], 80f);
        }

        // Updating Text Fields UI
        if (statusBmi != null)       statusBmi.setText("BMI: " + bmiStr);
        if (statusBp != null)        statusBp.setText("Blood Pressure: " + bpStr);
        if (statusSleep != null)     statusSleep.setText("Sleep Duration: " + sleepStr + " hrs");
        if (statusHeartRate != null) statusHeartRate.setText("Heart Rate: " + heartStr + " BPM");
        if (statusSteps != null)     statusSteps.setText("Daily Steps: " + stepsStr);

        // BMI Encoding Block (Normal=0, Overweight=1, Obese=2)
        float bmiEncoded = 0.0f;
        if (rawBmi >= 30.0f)      bmiEncoded = 2.0f;
        else if (rawBmi >= 25.0f) bmiEncoded = 1.0f;

        // ✅ FIX 3: Z-score normalization using scaler_stats.json (replaces wrong Min-Max scaling)
        // Feature order MUST match training: Systolic, Diastolic, BMI_encoded, Daily Steps, Heart Rate, Sleep Duration
        float[] mean  = new float[6];
        float[] scale = new float[6];

        try {
            InputStream is = getAssets().open("scaler_stats.json");
            byte[] buffer = new byte[is.available()];
            is.read(buffer);
            is.close();

            String json = new String(buffer);
            JSONObject obj       = new JSONObject(json);
            JSONArray meanArr    = obj.getJSONArray("mean");
            JSONArray scaleArr   = obj.getJSONArray("scale");

            for (int i = 0; i < 6; i++) {
                mean[i]  = (float) meanArr.getDouble(i);
                scale[i] = (float) scaleArr.getDouble(i);
            }

            Log.d("Scaler", "scaler_stats.json loaded successfully.");

        } catch (Exception e) {
            Log.e("Scaler", "Failed to load scaler_stats.json: " + e.getMessage());
            Toast.makeText(this, "Scaler load failed! Check assets folder.", Toast.LENGTH_LONG).show();
            return;
        }

        // ✅ FIX 4: 6-feature input array matching training pipeline exactly
        float[][] inputFeatures = new float[][]{{
                (systolic      - mean[0]) / scale[0],   // Systolic BP
                (diastolic     - mean[1]) / scale[1],   // Diastolic BP
                (bmiEncoded    - mean[2]) / scale[2],   // BMI encoded
                (steps         - mean[3]) / scale[3],   // Daily Steps
                (heartRate     - mean[4]) / scale[4],   // Heart Rate
                (sleepDuration - mean[5]) / scale[5]    // Sleep Duration
        }};

        float[][] outputProbability = new float[1][1];
        float apneaProbability = 0.0f;

        if (tflite != null) {
            tflite.run(inputFeatures, outputProbability);
            apneaProbability = outputProbability[0][0];
        }

        float calculatedRiskScore = apneaProbability * 10.0f;
        tvScoreValue.setText(String.format("%.1f", calculatedRiskScore));

        float percentageValue = apneaProbability * 100f;

        if (halfCircleGauge != null) {
            ObjectAnimator progressAnimator = ObjectAnimator.ofFloat(halfCircleGauge, "progress", 0f, percentageValue);
            progressAnimator.setDuration(1500);
            progressAnimator.setInterpolator(new DecelerateInterpolator());
            progressAnimator.start();
        }

        // Metrics Status Bars Progress
        int bmiProgress = 30;
        if (rawBmi >= 30.0f)      bmiProgress = 100;
        else if (rawBmi >= 25.0f) bmiProgress = 65;

        int bpProgress = 30;
        if (systolic >= 140f)      bpProgress = 100;
        else if (systolic >= 120f) bpProgress = 65;

        int sleepProgress = 65;
        if (sleepDuration < 6.5f) sleepProgress = 30;
        else if (sleepDuration > 9.0f) sleepProgress = 100;

        int heartProgress = 65;
        if (heartRate < 60f)      heartProgress = 30;
        else if (heartRate > 80f) heartProgress = 100;

        int stepsProgress = 100;
        if (steps <= 4000f)       stepsProgress = 30;
        else if (steps <= 8000f)  stepsProgress = 65;

        if (barBmi != null)       ObjectAnimator.ofInt(barBmi,       "progress", 0, bmiProgress).setDuration(1500).start();
        if (barBp != null)        ObjectAnimator.ofInt(barBp,        "progress", 0, bpProgress).setDuration(1500).start();
        if (barSleep != null)     ObjectAnimator.ofInt(barSleep,     "progress", 0, sleepProgress).setDuration(1500).start();
        if (barHeartRate != null) ObjectAnimator.ofInt(barHeartRate, "progress", 0, heartProgress).setDuration(1500).start();
        if (barSteps != null)     ObjectAnimator.ofInt(barSteps,     "progress", 0, stepsProgress).setDuration(1500).start();

        // Prediction Label with 3-zone risk logic
        if (apneaProbability >= 0.65f) {
            tvTodayPrediction.setText("Sleep Apnea Detected (High Risk)! Please consult a specialist.");
            tvTodayPrediction.setTextColor(Color.parseColor("#FF8A8A"));
        } else if (apneaProbability >= 0.35f) {
            tvTodayPrediction.setText("Borderline/Moderate risk patterns detected. Track sleep positions.");
            tvTodayPrediction.setTextColor(Color.parseColor("#FFE380"));
        } else {
            tvTodayPrediction.setText("No Sleep Apnea Detected (Low Risk). Sleep well!");
            tvTodayPrediction.setTextColor(Color.parseColor("#A7F3D0"));
        }

        // ডাইনামিক কন্ডিশনাল রিকমেন্ডেশন ইঞ্জিন কল
        setupDynamicInsights(steps, sleepDuration, rawBmi);

        // রুম ডাটাবেস সেভ ও রিয়েল ডেটা গ্রাফ আপডেট ব্লক
        try {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault());
            String currentDateAndTime = sdf.format(new java.util.Date());

            AppDatabase db = AppDatabase.getInstance(this);

            HistoryRecord newRecord = new HistoryRecord(
                    currentDateAndTime,
                    bmiStr   != null ? bmiStr   : "0.0",
                    bpStr    != null ? bpStr    : "120/80",
                    sleepStr != null ? sleepStr : "0.0",
                    heartStr != null ? heartStr : "72",
                    stepsStr != null ? stepsStr : "0",
                    String.format("%.1f", calculatedRiskScore)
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

    // === স্মার্ট ডাইনামিক রিকমেন্ডেশন মেকার লজিক ===
    private void setupDynamicInsights(float steps, float sleepDuration, float bmi) {
        List<String> insightsList = new ArrayList<>();

        // ১. হাঁটা এবং ঘুমের ইন্টারকানেকশন কন্ডিশন
        if (steps > 8000) {
            insightsList.add("Your sleep improves when you walk more. Excellent walking activity today!");
        } else {
            insightsList.add("Daily walking improves breathing stability. Try increasing your steps.");
        }

        // ২. লেট স্লিপ এবং স্লিপ কোয়ালিটি লজিক
        if (sleepDuration < 6.0f) {
            insightsList.add("Late sleep reduces recovery quality. Aim for at least 7 hours tonight.");
            insightsList.add("Low sleep → triggers more snoring events and frequent airway closures.");
        }

        // ৩. লো স্লিপ + হাই বিএমআই রিক্স কম্বিনেশন
        if (sleepDuration < 6.5f && bmi >= 25.0f) {
            insightsList.add("Low sleep + high BMI increases risk parameters significantly.");
        }

        // ৪. ওজনের ও স্নোরিং ইন্টার-লজিক (BMI > 30)
        if (bmi >= 30.0f) {
            insightsList.add("Snoring increases when BMI > 30. Reducing weight may reduce snoring frequency.");
            insightsList.add("Frequent snoring detected → indicates possible airway obstruction pattern.");
        } else if (bmi >= 25.0f) {
            insightsList.add("Weight management and sleeping on your side helps reduce mild airway stress.");
        }

        // ৫. স্নোরিং ও লো স্লিপ নাইটস কন্ডিশন
        if (sleepDuration < 6.5f) {
            insightsList.add("Snoring patterns typically increase on low sleep nights. Avoid exhaustion.");
        }

        // ফলব্যাক ডিফেন্ডার (কোনো কন্ডিশন ফিলাপ না হলে সেফগার্ড)
        if (insightsList.isEmpty()) {
            insightsList.add("Maintain consistent sleep cycles and continue tracking daily metrics.");
        }

        // ViewPager2 তে অ্যাডাপ্টার বাইন্ড করা
        InsightsAdapter adapter = new InsightsAdapter(insightsList);
        vpRecommendations.setAdapter(adapter);

        // === স্বয়ংক্রিয় স্লাইডার ইঞ্জিন (৩ সেকেন্ড পর পর স্ক্রল) ===
        vpRecommendations.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                sliderHandler.removeCallbacks(sliderRunnable);
                sliderHandler.postDelayed(sliderRunnable, 3000);
            }
        });
    }

    // অটো-স্ক্রলিংয়ের রানএবল টাস্ক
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

    private MappedByteBuffer loadModelFile() throws IOException {
        AssetManager assetManager = this.getAssets();
        AssetFileDescriptor fileDescriptor = assetManager.openFd(MODEL_FILE);
        FileInputStream inputStream = new FileInputStream(fileDescriptor.getFileDescriptor());
        FileChannel fileChannel = inputStream.getChannel();
        long startOffset    = fileDescriptor.getStartOffset();
        long declaredLength = fileDescriptor.getDeclaredLength();
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength);
    }

    private float parseToFloat(String val, float fallback) {
        try { return (val != null && !val.isEmpty()) ? Float.parseFloat(val.trim()) : fallback; }
        catch (NumberFormatException e) { return fallback; }
    }

    // === ViewPager2 এর জন্য কাস্টম অ্যাডাপ্টার ক্লাস ===
    private static class InsightsAdapter extends RecyclerView.Adapter<InsightsAdapter.ViewHolder> {
        private final List<String> dataList;

        InsightsAdapter(List<String> dataList) {
            this.dataList = dataList;
        }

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
        public int getItemCount() {
            return dataList.size();
        }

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
        if (tflite != null) {
            tflite.close();
        }
        sliderHandler.removeCallbacks(sliderRunnable);
        super.onDestroy();
    }
}