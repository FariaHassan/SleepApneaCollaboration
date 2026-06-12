package com.example.sleepapnea2;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

import androidx.appcompat.app.AppCompatActivity;

public class Dashboard extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        // --- বটম ন্যাভিগেশন বার লিসেনারস ---
        findViewById(R.id.btnHome).setOnClickListener(v -> { });
        findViewById(R.id.btnInsomnia).setOnClickListener(v -> { });
        findViewById(R.id.btnSleepApnea).setOnClickListener(v -> {
            startActivity(new Intent(this, sleep_apnea_start.class));
        });
        findViewById(R.id.btnUser).setOnClickListener(v -> { });

        // --- নতুন যুক্ত করা Track Your Sleep বাটন লিসেনার ---
        Button btnTrackSleepDashboard = findViewById(R.id.btnTrackSleepDashboard);
        btnTrackSleepDashboard.setOnClickListener(v -> {
            Intent intent = new Intent(Dashboard.this, SleepDurationActivity.class);
            startActivity(intent);
        });
    }
}