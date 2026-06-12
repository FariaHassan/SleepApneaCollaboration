package com.example.sleepapnea2;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class sleep_apnea_manual_input extends AppCompatActivity {

    private EditText occupation, bmiInput, bpInput, heartRateInput, stepsInput, sleepDurationInput;
    private Button btnSubmitApnea;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_apnea_manual_input);

        // === ১. SharedPreferences থেকে অটোমেটিক স্লিপ ডিউরেশন তুলে আনা ===
        SharedPreferences sleepPrefs = getSharedPreferences("SleepPrefs", MODE_PRIVATE);
        float autoSleepDuration = sleepPrefs.getFloat("GLOBAL_SLEEP_DURATION", 7.0f);

        // ✅ FIX 1: Format to 1 decimal place only (was showing 7 digits before)
        String userSleep = String.format("%.1f", autoSleepDuration);

        // UI Initialization
        occupation      = findViewById(R.id.occupation);
        bmiInput        = findViewById(R.id.bmiInput);
        bpInput         = findViewById(R.id.bpInput);
        heartRateInput  = findViewById(R.id.heartRateInput);
        stepsInput      = findViewById(R.id.stepsInput);
        sleepDurationInput = findViewById(R.id.sleepDurationInput);
        btnSubmitApnea  = findViewById(R.id.btnSubmitApnea);

        // স্লিপ ডিউরেশন অটো-ফিল এবং লক
        if (sleepDurationInput != null) {
            sleepDurationInput.setText(userSleep + " hrs");
            sleepDurationInput.setEnabled(false);
        }

        // System Window Insets Management
        View mainView = findViewById(R.id.main);
        if (mainView != null) {
            ViewCompat.setOnApplyWindowInsetsListener(mainView, (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
                return insets;
            });
        }

        // ======= AUTO-FILL DATA FROM PROFILE MEMORY =======
        SharedPreferences userPrefs = getSharedPreferences("UserPrefs", MODE_PRIVATE);
        String savedBmi        = userPrefs.getString("SAVED_BMI", "");
        String savedOccupation = userPrefs.getString("SAVED_OCCUPATION", "");

        if (!savedBmi.isEmpty()) {
            bmiInput.setText(savedBmi);
        }
        if (!savedOccupation.isEmpty() && !savedOccupation.equalsIgnoreCase("Select Occupation")) {
            occupation.setText(savedOccupation);
        }
        // ===================================================

        btnSubmitApnea.setOnClickListener(v -> {
            String userOccupation = occupation.getText().toString().trim();
            String userBmi        = bmiInput.getText().toString().trim();
            String userBp         = bpInput.getText().toString().trim();
            String userHeart      = heartRateInput.getText().toString().trim();
            String userSteps      = stepsInput.getText().toString().trim();

            // ── Empty field check ──────────────────────────────────────────────
            if (userBmi.isEmpty() || userBp.isEmpty() || userSleep.isEmpty()
                    || userHeart.isEmpty() || userSteps.isEmpty()) {
                Toast.makeText(sleep_apnea_manual_input.this,
                        "Please fill all the core vital fields!", Toast.LENGTH_SHORT).show();
                return;
            }

            // ✅ FIX 2: Blood Pressure full validation
            // Step A — must contain "/"
            if (!userBp.contains("/")) {
                Toast.makeText(sleep_apnea_manual_input.this,
                        "Wrong input! Enter Blood Pressure as numbers only",
                        Toast.LENGTH_LONG).show();
                return;
            }

            // Step B — split and validate both parts are numeric integers
            String[] bpParts = userBp.split("/");
            if (bpParts.length != 2) {
                Toast.makeText(sleep_apnea_manual_input.this,
                        "Wrong input! Blood Pressure must have exactly one '/'",
                        Toast.LENGTH_LONG).show();
                return;
            }

            float systolic  = -1f;
            float diastolic = -1f;
            try {
                systolic  = Float.parseFloat(bpParts[0].trim());
                diastolic = Float.parseFloat(bpParts[1].trim());
            } catch (NumberFormatException e) {
                // Catches "abc/80", "120/xyz", "ab/cd" etc.
                Toast.makeText(sleep_apnea_manual_input.this,
                        "Wrong input! Blood Pressure must contain numbers only",
                        Toast.LENGTH_LONG).show();
                return;
            }

            // Step C — realistic range check
            if (systolic < 70 || systolic > 220) {
                Toast.makeText(sleep_apnea_manual_input.this,
                        "Wrong input! Systolic BP should be between 70 and 220",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (diastolic < 40 || diastolic > 140) {
                Toast.makeText(sleep_apnea_manual_input.this,
                        "Wrong input! Diastolic BP should be between 40 and 140",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (diastolic >= systolic) {
                Toast.makeText(sleep_apnea_manual_input.this,
                        "Wrong input! Systolic must be greater than Diastolic",
                        Toast.LENGTH_LONG).show();
                return;
            }

            // ── BMI numeric check
            try {
                float bmiVal = Float.parseFloat(userBmi);
                if (bmiVal < 10 || bmiVal > 60) {
                    Toast.makeText(sleep_apnea_manual_input.this,
                            "Wrong input! BMI should be between 10 and 60",
                            Toast.LENGTH_LONG).show();
                    return;
                }
            } catch (NumberFormatException e) {
                Toast.makeText(sleep_apnea_manual_input.this,
                        "Wrong input! BMI must be a number (e.g., 22.5)",
                        Toast.LENGTH_LONG).show();
                return;
            }

            // ── Heart Rate numeric check
            try {
                float hrVal = Float.parseFloat(userHeart);
                if (hrVal < 30 || hrVal > 200) {
                    Toast.makeText(sleep_apnea_manual_input.this,
                            "Wrong input! Heart Rate should be between 30 and 200 BPM",
                            Toast.LENGTH_LONG).show();
                    return;
                }
            } catch (NumberFormatException e) {
                Toast.makeText(sleep_apnea_manual_input.this,
                        "Wrong input! Heart Rate must be a number (e.g., 72)",
                        Toast.LENGTH_LONG).show();
                return;
            }

            // ── Daily Steps numeric check ──────────────────────────────────────
            try {
                float stepsVal = Float.parseFloat(userSteps);
                if (stepsVal < 0 || stepsVal > 100000) {
                    Toast.makeText(sleep_apnea_manual_input.this,
                            "Wrong input! Daily Steps should be between 0 and 100,000",
                            Toast.LENGTH_LONG).show();
                    return;
                }
            } catch (NumberFormatException e) {
                Toast.makeText(sleep_apnea_manual_input.this,
                        "Wrong input! Daily Steps must be a number (e.g., 6000)",
                        Toast.LENGTH_LONG).show();
                return;
            }

            // ── All validations passed — proceed to result ─────────────────────
            Intent intent = new Intent(sleep_apnea_manual_input.this, sleep_apnea_result.class);
            intent.putExtra("PARAM_OCCUPATION", userOccupation);
            intent.putExtra("PARAM_BMI",        userBmi);
            intent.putExtra("PARAM_BP",         userBp);
            intent.putExtra("PARAM_HEART",      userHeart);
            intent.putExtra("PARAM_STEPS",      userSteps);
            intent.putExtra("PARAM_SLEEP",      userSleep);
            startActivity(intent);
        });
    }
}