package com.example.sleepapnea2;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.health.connect.client.PermissionController;
import androidx.lifecycle.LifecycleOwnerKt;

import java.util.Set;

public class sleep_apnea_auto_sync extends AppCompatActivity {

    private EditText occupation, bmiInput, bpInput, heartRateInput, stepsInput, sleepDurationInput;
    private Button btnSubmitApnea, btnSyncNow;
    private String userSleep;

    private final ActivityResultLauncher<Set<String>> permissionLauncher =
            registerForActivityResult(
                    PermissionController.createRequestPermissionResultContract(),
                    granted -> {
                        // Sync with whatever was granted, even if it's not everything —
                        // doSyncNow()/HealthSyncEngine now handle partial grants correctly.
                        if (!granted.isEmpty()) {
                            doSyncNow();
                        } else {
                            Toast.makeText(this,
                                    "Permission denied — please fill fields manually",
                                    Toast.LENGTH_LONG).show();
                        }
                    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_apnea_auto_sync);

        SharedPreferences sleepPrefs = getSharedPreferences("SleepPrefs", MODE_PRIVATE);
        float autoSleepDuration = sleepPrefs.getFloat("GLOBAL_SLEEP_DURATION", 7.0f);
        userSleep = String.format("%.1f", autoSleepDuration);

        occupation         = findViewById(R.id.occupation);
        bmiInput           = findViewById(R.id.bmiInput);
        bpInput            = findViewById(R.id.bpInput);
        heartRateInput     = findViewById(R.id.heartRateInput);
        stepsInput         = findViewById(R.id.stepsInput);
        sleepDurationInput = findViewById(R.id.sleepDurationInput);
        btnSubmitApnea     = findViewById(R.id.btnSubmitApnea);
        btnSyncNow         = findViewById(R.id.btnSyncNow);

        if (sleepDurationInput != null) {
            sleepDurationInput.setText(userSleep + " hrs");
            sleepDurationInput.setEnabled(false);
        }

        View mainView = findViewById(R.id.main);
        if (mainView != null) {
            ViewCompat.setOnApplyWindowInsetsListener(mainView, (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
                return insets;
            });
        }

        SharedPreferences userPrefs = getSharedPreferences("UserPrefs", MODE_PRIVATE);
        String savedOccupation = userPrefs.getString("SAVED_OCCUPATION", "");
        if (!savedOccupation.isEmpty() && !savedOccupation.equalsIgnoreCase("Select Occupation")) {
            occupation.setText(savedOccupation);
        }

        // ======= THE SYNC BUTTON (with first-time primer dialog) =======
        btnSyncNow.setOnClickListener(v -> {
            SharedPreferences syncPrefs = getSharedPreferences("SyncPrefs", MODE_PRIVATE);
            boolean primerShown = syncPrefs.getBoolean("PRIMER_SHOWN", false);

            if (primerShown) {
                doSyncNow();
            } else {
                new AlertDialog.Builder(sleep_apnea_auto_sync.this)
                        .setTitle("Connect to Health Connect")
                        .setMessage("Your phone will now ask for permission to read your health data (heart rate, steps, blood pressure, weight, height).\n\nYou can allow only some of these if you prefer — whatever you allow will be auto-filled, and you can fill the rest manually.")
                        .setPositiveButton("OK", (dialog, which) -> {
                            syncPrefs.edit().putBoolean("PRIMER_SHOWN", true).apply();
                            doSyncNow();
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            }
        });

        // ======= PROCEED — identical validations to your manual page =======
        btnSubmitApnea.setOnClickListener(v -> {
            String userOccupation = occupation.getText().toString().trim();
            String userBmi   = bmiInput.getText().toString().trim();
            String userBp    = bpInput.getText().toString().trim();
            String userHeart = heartRateInput.getText().toString().trim();
            String userSteps = stepsInput.getText().toString().trim();

            if (userBmi.isEmpty() || userBp.isEmpty() || userSleep.isEmpty()
                    || userHeart.isEmpty() || userSteps.isEmpty()) {
                Toast.makeText(this, "Please fill all the core vital fields!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!userBp.contains("/")) {
                Toast.makeText(this, "Wrong input! Enter Blood Pressure as numbers only", Toast.LENGTH_LONG).show();
                return;
            }
            String[] bpParts = userBp.split("/");
            if (bpParts.length != 2) {
                Toast.makeText(this, "Wrong input! Blood Pressure must have exactly one '/'", Toast.LENGTH_LONG).show();
                return;
            }
            float systolic, diastolic;
            try {
                systolic  = Float.parseFloat(bpParts[0].trim());
                diastolic = Float.parseFloat(bpParts[1].trim());
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Wrong input! Blood Pressure must contain numbers only", Toast.LENGTH_LONG).show();
                return;
            }
            if (systolic < 70 || systolic > 220) {
                Toast.makeText(this, "Wrong input! Systolic BP should be between 70 and 220", Toast.LENGTH_LONG).show();
                return;
            }
            if (diastolic < 40 || diastolic > 140) {
                Toast.makeText(this, "Wrong input! Diastolic BP should be between 40 and 140", Toast.LENGTH_LONG).show();
                return;
            }
            if (diastolic >= systolic) {
                Toast.makeText(this, "Wrong input! Systolic must be greater than Diastolic", Toast.LENGTH_LONG).show();
                return;
            }
            try {
                float bmiVal = Float.parseFloat(userBmi);
                if (bmiVal < 10 || bmiVal > 60) {
                    Toast.makeText(this, "Wrong input! BMI should be between 10 and 60", Toast.LENGTH_LONG).show();
                    return;
                }
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Wrong input! BMI must be a number (e.g., 22.5)", Toast.LENGTH_LONG).show();
                return;
            }
            try {
                float hrVal = Float.parseFloat(userHeart);
                if (hrVal < 30 || hrVal > 200) {
                    Toast.makeText(this, "Wrong input! Heart Rate should be between 30 and 200 BPM", Toast.LENGTH_LONG).show();
                    return;
                }
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Wrong input! Heart Rate must be a number (e.g., 72)", Toast.LENGTH_LONG).show();
                return;
            }
            try {
                float stepsVal = Float.parseFloat(userSteps);
                if (stepsVal < 0 || stepsVal > 100000) {
                    Toast.makeText(this, "Wrong input! Daily Steps should be between 0 and 100,000", Toast.LENGTH_LONG).show();
                    return;
                }
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Wrong input! Daily Steps must be a number (e.g., 6000)", Toast.LENGTH_LONG).show();
                return;
            }

            Intent intent = new Intent(this, sleep_apnea_result.class);
            intent.putExtra("PARAM_OCCUPATION", userOccupation);
            intent.putExtra("PARAM_BMI",   userBmi);
            intent.putExtra("PARAM_BP",    userBp);
            intent.putExtra("PARAM_HEART", userHeart);
            intent.putExtra("PARAM_STEPS", userSteps);
            intent.putExtra("PARAM_SLEEP", userSleep);
            startActivity(intent);
        });
    }

    // ======= THE ACTUAL SYNC WORK (one method, called from button AND permission callback) =======
    private void doSyncNow() {
        btnSyncNow.setEnabled(false);
        btnSyncNow.setText("Syncing...");

        // Uses the Activity's lifecycleScope so the coroutine is cancelled
        // automatically on rotation/back-press instead of leaking or calling
        // back into a destroyed view.
        HealthSyncEngine.sync(this, LifecycleOwnerKt.getLifecycleScope(this), new HealthSyncEngine.SyncCallback() {
            @Override
            public void onResult(SyncResult r) {
                if (r.getHeartRate() != null) {
                    heartRateInput.setText(String.valueOf(Math.round(r.getHeartRate())));
                }
                if (r.getSteps() != null) {
                    stepsInput.setText(String.valueOf(r.getSteps()));
                }
                if (r.getBmi() != null) {
                    bmiInput.setText(String.format("%.1f", r.getBmi()));
                }
                if (r.getSystolic() != null && r.getDiastolic() != null) {
                    bpInput.setText(Math.round(r.getSystolic()) + "/" + Math.round(r.getDiastolic()));
                }

                String msg = r.getFilledCount() + " of 4 values synced — please fill the rest manually";
                if (!r.getPartialFailures().isEmpty()) {
                    msg += " (some readings were skipped as out-of-range or unavailable)";
                }
                Toast.makeText(sleep_apnea_auto_sync.this, msg, Toast.LENGTH_LONG).show();
                btnSyncNow.setEnabled(true);
                btnSyncNow.setText("⟳ Sync from Health App");
            }

            @Override
            public void onError(String message) {
                Toast.makeText(sleep_apnea_auto_sync.this, message, Toast.LENGTH_LONG).show();
                btnSyncNow.setEnabled(true);
                btnSyncNow.setText("⟳ Sync from Health App");
            }

            @Override
            public void onPermissionsNeeded(Set<String> missing) {
                btnSyncNow.setEnabled(true);
                btnSyncNow.setText("⟳ Sync from Health App");
                permissionLauncher.launch(missing);
            }
        });
    }
}