package com.example.sleepapnea2;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;

public class SleepApneaRiskEvaluator extends AppCompatActivity {

    private ProgressBar halfCircleGauge;
    private TextView tvScoreValue, tvTodayPrediction;
    private TextView statusBmi, statusBp, statusSleep, statusHeartRate, statusSteps;
    private Button btnHistory, btnSnoreMore;
    private RecyclerView rvRecommendations;
    private ViewPager2 vpRecommendations;

    private Interpreter tflite;
    private final String MODEL_FILE = "sleep_apnea_model.tflite";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_sleep_apnea_result); // Links perfectly with your layout xml

        // UI Core Binding Pipeline
        halfCircleGauge = findViewById(R.id.halfCircleGauge);
        tvScoreValue = findViewById(R.id.tvScoreValue);
        tvTodayPrediction = findViewById(R.id.tvTodayPrediction);

        statusBmi = findViewById(R.id.statusBmi);
        statusBp = findViewById(R.id.statusBp);
        statusSleep = findViewById(R.id.statusSleep);
        statusHeartRate = findViewById(R.id.statusHeartRate);
        statusSteps = findViewById(R.id.statusSteps);


        btnHistory = findViewById(R.id.btnHistory);
        btnSnoreMore = findViewById(R.id.btnSnoreMore);

        Button btnSnoreMore = findViewById(R.id.btnSnoreMore);


        // Native TFLite Interpreter Core Loader
        try {
            tflite = new Interpreter(loadModelFile());
            Log.d("TFLite_Debug", "Sleep Apnea Classifier Neural Engine successfully loaded.");
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Model Fail! Check assets folder config.", Toast.LENGTH_LONG).show();
            Log.e("TFLite_Debug", "Fatal Interpreter mapping exception: " + e.getMessage());
        }

        // Fetching Input Metrics Bundle from Previous Screen Intent
        Intent intent = getIntent();
        String bmiStr = intent.getStringExtra("PARAM_BMI");
        String bpStr = intent.getStringExtra("PARAM_BP");
        String stepsStr = intent.getStringExtra("PARAM_STEPS");
        String heartStr = intent.getStringExtra("PARAM_HEART");
        String sleepStr = intent.getStringExtra("PARAM_SLEEP");

        // Parsing String values to Numeric Float
        float rawBmi = parseToFloat(bmiStr, 22.0f);
        float steps = parseToFloat(stepsStr, 6000f);
        float heartRate = parseToFloat(heartStr, 72f);
        float sleepDuration = parseToFloat(sleepStr, 7.0f);

        float systolic = 120f;
        if (bpStr != null && bpStr.contains("/")) {
            systolic = parseToFloat(bpStr.split("/")[0], 120f);
        }

        // Updating Text Fields UI for user metrics confirmation
        if (statusBmi != null) statusBmi.setText("BMI: " + bmiStr);
        if (statusBp != null) statusBp.setText("Blood Pressure: " + bpStr);
        if (statusSleep != null) statusSleep.setText("Sleep Duration: " + sleepStr + " hrs");
        if (statusHeartRate != null) statusHeartRate.setText("Heart Rate: " + heartStr + " BPM");
        if (statusSteps != null) statusSteps.setText("Daily Steps: " + stepsStr);

        // Python Encoder Simulation (0.0=Normal, 1.0=Overweight, 2.0=Obese)
        float bmiEncoded = 0.0f;
        if (rawBmi >= 30.0f) bmiEncoded = 2.0f;
        else if (rawBmi >= 25.0f) bmiEncoded = 1.0f;

        // Custom Java MinMaxScaler Implementation matching Python Engine Dataset limits
        float scaledBmi = (bmiEncoded - 0.0f) / (2.0f - 0.0f);
        float scaledSystolic = (systolic - 115.0f) / (142.0f - 115.0f);
        float scaledSleep = (sleepDuration - 5.8f) / (8.5f - 5.8f);
        float scaledHeart = (heartRate - 65.0f) / (86.0f - 65.0f);
        float scaledSteps = (steps - 3000f) / (10000f - 3000f);

        // Bound Clamping (0.0 to 1.0 limits guard)
        scaledBmi = Math.max(0f, Math.min(1f, scaledBmi));
        scaledSystolic = Math.max(0f, Math.min(1f, scaledSystolic));
        scaledSleep = Math.max(0f, Math.min(1f, scaledSleep));
        scaledHeart = Math.max(0f, Math.min(1f, scaledHeart));
        scaledSteps = Math.max(0f, Math.min(1f, scaledSteps));

        // Setting up Multi-dimensional Pure Primitive Array Input [1][5]
        float[][] inputFeatures = new float[][]{{
                scaledBmi, scaledSystolic, scaledSleep, scaledHeart, scaledSteps
        }};

        // Preparing Output Array [1][1] to capture Sigmoid Prediction
        float[][] outputProbability = new float[1][1];
        float apneaProbability = 0.0f;

        if (tflite != null) {
            tflite.run(inputFeatures, outputProbability);
            apneaProbability = outputProbability[0][0]; // Captures value between 0.0 and 1.0
            Log.d("TFLite_Debug", "Intelligent Model Network Output: " + apneaProbability);
        }

        // Projecting 0.0-1.0 probability range directly into a 0-10 user metric score
        float calculatedRiskScore = apneaProbability * 10.0f;
        tvScoreValue.setText(String.format("%.1f", calculatedRiskScore));

        // Animate Half Circle Radial Gauge Custom Progress Ring
        int finalProgressValue = (int) (calculatedRiskScore * 10);
        ObjectAnimator progressAnimator = ObjectAnimator.ofInt(halfCircleGauge, "progress", 0, finalProgressValue);
        progressAnimator.setDuration(1500);
        progressAnimator.setInterpolator(new DecelerateInterpolator());
        progressAnimator.start();

        // Dynamic Clinical Alert Diagnostics Router
        if (apneaProbability >= 0.65f) {
            tvTodayPrediction.setText("Tonight's Outlook: Sleep Apnea Detected (High Risk)! Please consult a specialist.");
            tvTodayPrediction.setTextColor(Color.parseColor("#FF8A8A")); // Soft Warning Red
        } else if (apneaProbability >= 0.35f) {
            tvTodayPrediction.setText("Tonight's Outlook: Borderline/Moderate risk patterns detected. Track sleep positions.");
            tvTodayPrediction.setTextColor(Color.parseColor("#FFE380")); // Warning Yellow
        } else {
            tvTodayPrediction.setText("Tonight's Outlook: No Sleep Apnea Detected (Low Risk). Sleep well!");
            tvTodayPrediction.setTextColor(Color.parseColor("#A7F3D0")); // Healthy Mint Green
        }

        setupRecommendationsList();
    }

    private MappedByteBuffer loadModelFile() throws IOException {
        AssetManager assetManager = this.getAssets();
        AssetFileDescriptor fileDescriptor = assetManager.openFd(MODEL_FILE);
        FileInputStream inputStream = new FileInputStream(fileDescriptor.getFileDescriptor());
        FileChannel fileChannel = inputStream.getChannel();
        long startOffset = fileDescriptor.getStartOffset();
        long declaredLength = fileDescriptor.getDeclaredLength();
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength);
    }

    private float parseToFloat(String val, float fallback) {
        try { return (val != null && !val.isEmpty()) ? Float.parseFloat(val) : fallback; }
        catch (NumberFormatException e) { return fallback; }
    }

    private void setupRecommendationsList() {
        rvRecommendations.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        List<RecommendationItem> list = new ArrayList<>();
        list.add(new RecommendationItem("Sleep Position Guide", android.R.drawable.ic_menu_compass));
        list.add(new RecommendationItem("Avoid Sedentary Habits", android.R.drawable.ic_menu_directions));
        list.add(new RecommendationItem("Maintain Optimal BMI", android.R.drawable.ic_menu_manage));
        rvRecommendations.setAdapter(new RecommendationsAdapter(list));
    }

    public static class RecommendationItem {
        String title; int iconRes;
        RecommendationItem(String title, int iconRes) { this.title = title; this.iconRes = iconRes; }
    }

    private class RecommendationsAdapter extends RecyclerView.Adapter<RecommendationsAdapter.RecViewHolder> {
        private final List<RecommendationItem> items;
        RecommendationsAdapter(List<RecommendationItem> items) { this.items = items; }

        @NonNull
        @Override
        public RecViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(android.R.layout.activity_list_item, parent, false);
            return new RecViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecViewHolder holder, int position) {
            RecommendationItem item = items.get(position);
            holder.text.setText(item.title);
            holder.text.setTextColor(Color.WHITE);
            holder.text.setTextSize(12);
            holder.img.setImageResource(item.iconRes);
            holder.itemView.setPadding(20, 10, 20, 10);
            holder.itemView.setBackgroundColor(Color.parseColor("#2A2A40"));

            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) holder.itemView.getLayoutParams();
            params.setMargins(10, 0, 10, 0);
            holder.itemView.setLayoutParams(params);
        }

        @Override
        public int getItemCount() { return items.size(); }

        class RecViewHolder extends RecyclerView.ViewHolder {
            TextView text; ImageView img;
            RecViewHolder(View v) { super(v); text = v.findViewById(android.R.id.text1); img = v.findViewById(android.R.id.icon); }
        }
    }

    @Override
    protected void onDestroy() {
        if (tflite != null) {
            tflite.close();
        }
        super.onDestroy();
    }
}