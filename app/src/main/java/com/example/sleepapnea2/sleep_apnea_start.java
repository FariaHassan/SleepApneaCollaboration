package com.example.sleepapnea2;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

public class sleep_apnea_start extends AppCompatActivity {

    private Button manualBtn, autoBtn,historyBtn;
    //private boolean isHealthConnectSimulated = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_sleep_apnea_start);

        manualBtn = findViewById(R.id.manualBtn);
        autoBtn = findViewById(R.id.autoBtn);
        historyBtn = findViewById(R.id.historyBtn);


        // ==========================================
        // OPTION 1: OPTIMIZED MANUAL ENTRY SYSTEM
        // ==========================================
        manualBtn.setOnClickListener(v -> {
            Toast.makeText(sleep_apnea_start.this, "Opening Manual Data Entry Log...", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(sleep_apnea_start.this, sleep_apnea_manual_input.class);
            startActivity(intent);
        });
        historyBtn.setOnClickListener(v -> {
            Toast.makeText(sleep_apnea_start.this, "Opening History Log...", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(sleep_apnea_start.this,HistoryActivity.class);
            startActivity(intent);
        });

        // ==========================================
        // OPTION 2: HEALTH CONNECT API / AUTO-SYNC SYSTEM
        // ==========================================
        /*autoBtn.setOnClickListener(v -> {
            Toast.makeText(sleep_apnea_start.this, "Connecting to Health Connect API...", Toast.LENGTH_SHORT).show();

            if (isHealthConnectSimulated) {
                // Fetching real-time automated data packages from device database structure
                // Real Android app-e eta user-er saved biometric parameter dynamic fetch line active hobe
                String autoBmi = "27.2";          // Synced BMI tracking logs
                String autoBp = "135/88";         // Synced Blood Pressure monitor telemetry
                String autoHeartRate = "76";      // Synced Heart Rate structural vector
                String autoSteps = "8200";        // Background steps counter hardware buffer
                String autoSleepDuration = "6.4"; // Automatic sleep tracking engine clock output
                String occupation = "Student";    // Profile default metadata value


                Intent intent = new Intent(sleep_apnea_start.this, sleep_apnea_result.class);
                intent.putExtra("PARAM_OCCUPATION", occupation);
                intent.putExtra("PARAM_BMI", autoBmi);
                intent.putExtra("PARAM_BP", autoBp);
                intent.putExtra("PARAM_HEART", autoHeartRate);
                intent.putExtra("PARAM_STEPS", autoSteps);
                intent.putExtra("PARAM_SLEEP", autoSleepDuration);

                startActivity(intent);
            } else {
                Toast.makeText(sleep_apnea_start.this, "Health Connect sync failed! Please try manual layout entry.", Toast.LENGTH_LONG).show();
            }
        });*/
    }
}