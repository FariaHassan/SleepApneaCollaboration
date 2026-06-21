package com.example.sleepapnea2;

import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Calendar;
import java.util.Locale;

public class SleepDurationActivity extends AppCompatActivity {

    private Button btnLiveTrack, btnBedtime, btnWakeup, btnConfirmSleep, btnResetSleep;
    private TextView tvLiveStatus, tvCalculatedDuration;

    // ম্যানুয়াল ট্র্যাকিং ভ্যারিয়েবল
    private int bedHour = -1, bedMinute = -1;
    private int wakeHour = -1, wakeMinute = -1;

    private float finalSleepDuration = 0.0f;
    private boolean isTracking = false;

    private SharedPreferences sharedPreferences;
    private SleepRecorder recorder = new SleepRecorder(); // add this at the top of your Activity class

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sleep_duration);

        // UI Initialization
        btnLiveTrack = findViewById(R.id.btnLiveTrack);
        btnBedtime = findViewById(R.id.btnBedtime);
        btnWakeup = findViewById(R.id.btnWakeup);
        btnConfirmSleep = findViewById(R.id.btnConfirmSleep);
        btnResetSleep = findViewById(R.id.btnResetSleep);
        tvLiveStatus = findViewById(R.id.tvLiveStatus);
        tvCalculatedDuration = findViewById(R.id.tvCalculatedDuration);

        sharedPreferences = getSharedPreferences("SleepPrefs", MODE_PRIVATE);
        restoreTrackingState();

        // --- ১. ওয়ান-ট্যাপ লাইভ ট্র্যাকিং লজিক (সম্পূর্ণ আলাদা লেআউট টেক্সট) ---
        // ── ADD HERE ─────────────────────────────────────────────
        if (androidx.core.content.ContextCompat.checkSelfPermission(this,
                android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            androidx.core.app.ActivityCompat.requestPermissions(this,
                    new String[]{android.Manifest.permission.RECORD_AUDIO}, 100);
        }

        btnLiveTrack.setOnClickListener(v -> {
            if (!isTracking) {

                long startTime = System.currentTimeMillis();

                Calendar cal = Calendar.getInstance();
                String liveBedtimeText = "Bedtime: " + formatTimeWithAMPM(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)) + " (Tracking...)";
                tvLiveStatus.setText(liveBedtimeText);

                sharedPreferences.edit()
                        .putLong("START_TIME", startTime)
                        .putBoolean("IS_TRACKING", true)
                        .putString("SAVED_LIVE_STATUS_STR", liveBedtimeText)
                        .apply();

                // Saves to app's private cache — not visible in Files app
                String wavPath = getCacheDir() + "/sleep_" + startTime + ".wav";
                recorder.startRecording(wavPath);
                sharedPreferences.edit()
                        .putString("last_wav_path",    wavPath)
                        .putLong("recording_start_ms", startTime)
                        .putBoolean("recording_ready", false)
                        .apply();

                Toast.makeText(this, "🎙 Recording started...", Toast.LENGTH_SHORT).show();

                isTracking = true;
                setTrackingUI(true);

            } else {

                long startTime = sharedPreferences.getLong("START_TIME", 0);
                long endTime = System.currentTimeMillis();

                String liveStatusFinal = "Tracking completed.";
                if (startTime > 0 && endTime > startTime) {
                    long diffInMillis = endTime - startTime;
                    finalSleepDuration = (float) diffInMillis / (1000 * 60 * 60);

                    if (finalSleepDuration < 0.05f) finalSleepDuration = 0.1f;

                    tvCalculatedDuration.setText(String.format(Locale.getDefault(), "Total Sleep: %.1f hrs", finalSleepDuration));
                    sharedPreferences.edit().putFloat("GLOBAL_SLEEP_DURATION", finalSleepDuration).apply();

                    String savedBedStr = sharedPreferences.getString("SAVED_LIVE_STATUS_STR", "");
                    if (savedBedStr.contains(" (Tracking...)")) {
                        savedBedStr = savedBedStr.replace(" (Tracking...)", "");
                    }
                    Calendar cal = Calendar.getInstance();
                    String liveWakeupStr = "Wake-up: " + formatTimeWithAMPM(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
                    liveStatusFinal = savedBedStr + " | " + liveWakeupStr;
                }

                tvLiveStatus.setText(liveStatusFinal);

                sharedPreferences.edit()
                        .putBoolean("IS_TRACKING", false)
                        .putString("SAVED_LIVE_STATUS_STR", liveStatusFinal)
                        .apply();

                if (recorder.isRecording()) {
                    SleepRecorder.StopResult result = recorder.stopRecording();
                    sharedPreferences.edit()
                            .putString("last_wav_path",     result.wavPath)
                            .putLong("recording_start_ms",  result.recordingStartMs)
                            .putFloat("sleep_duration_sec", result.durationSec)
                            .putBoolean("recording_ready",  true)
                            .apply();

                    Toast.makeText(this, "✅ Sleep recorded! Check Snoring section for results.", Toast.LENGTH_LONG).show();

                    // Auto delete after analysis is done — add this after SnoringActivity finishes analysis
                    // new java.io.File(result.wavPath).delete();
                }

                isTracking = false;
                setTrackingUI(false);
            }
        });

        // --- ২. ম্যানুয়াল বেডটাইম পিকার (ওয়ান-ট্যাপ থেকে সম্পূর্ণ আলাদা) ---
        btnBedtime.setOnClickListener(v -> {
            TimePickerDialog dialog = new TimePickerDialog(this, (view, hourOfDay, minute) -> {
                bedHour = hourOfDay;
                bedMinute = minute;
                String formattedTime = "Bedtime: " + formatTimeWithAMPM(hourOfDay, minute);
                btnBedtime.setText(formattedTime);

                sharedPreferences.edit()
                        .putInt("BED_HOUR", bedHour)
                        .putInt("BED_MINUTE", bedMinute)
                        .putString("SAVED_MANUAL_BEDTIME_STR", formattedTime)
                        .apply();

                calculateManualDuration();
            }, 23, 0, false);
            dialog.show();
        });

        // --- ৩. ম্যানুয়াল ওয়েকআপ পিকার (কোনো মিক্সড লজিক ছাড়া) ---
        btnWakeup.setOnClickListener(v -> {
            TimePickerDialog dialog = new TimePickerDialog(this, (view, hourOfDay, minute) -> {
                wakeHour = hourOfDay;
                wakeMinute = minute;
                String formattedTime = "Wake-up: " + formatTimeWithAMPM(hourOfDay, minute);
                btnWakeup.setText(formattedTime);

                sharedPreferences.edit()
                        .putInt("WAKE_HOUR", wakeHour)
                        .putInt("WAKE_MINUTE", wakeMinute)
                        .putString("SAVED_MANUAL_WAKEUP_STR", formattedTime)
                        .apply();

                calculateManualDuration();
            }, 7, 0, false);
            dialog.show();
        });

        // --- ৪. রিসেট বাটন লজিক (সব ডাটা ক্লিয়ার করে অরিজিনাল অবস্থায় আনবে) ---
        btnResetSleep.setOnClickListener(v -> {
            sharedPreferences.edit().clear().apply();

            // ভ্যারিয়েবল রিসেট
            bedHour = -1; bedMinute = -1;
            wakeHour = -1; wakeMinute = -1;
            finalSleepDuration = 0.0f;
            isTracking = false;

            // UI ডিফল্ট স্টেট
            tvLiveStatus.setText("Not Tracking");
            btnBedtime.setText("Set Bedtime");
            btnWakeup.setText("Set Wake-up");
            tvCalculatedDuration.setText("Total Sleep: 0.0 hrs");
            setTrackingUI(false);

            Toast.makeText(this, "All sleep tracking data cleared!", Toast.LENGTH_SHORT).show();
        });

        // --- ৫. প্রোসিড / কনফার্ম বাটন ---
        btnConfirmSleep.setOnClickListener(v -> {
            if (finalSleepDuration <= 0.0f) {
                Toast.makeText(this, "Please track live or input manual sleep hours first!", Toast.LENGTH_SHORT).show();
                return;
            }

            Toast.makeText(this, "Sleep data synced successfully!", Toast.LENGTH_SHORT).show();

            Intent intent = new Intent(SleepDurationActivity.this, Dashboard.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
    }

    private void calculateManualDuration() {
        if (bedHour != -1 && wakeHour != -1) {
            Calendar bedCal = Calendar.getInstance();
            bedCal.set(Calendar.HOUR_OF_DAY, bedHour);
            bedCal.set(Calendar.MINUTE, bedMinute);

            Calendar wakeCal = Calendar.getInstance();
            wakeCal.set(Calendar.HOUR_OF_DAY, wakeHour);
            wakeCal.set(Calendar.MINUTE, wakeMinute);

            if (wakeCal.before(bedCal)) {
                wakeCal.add(Calendar.DATE, 1);
            }

            long diffInMillis = wakeCal.getTimeInMillis() - bedCal.getTimeInMillis();
            finalSleepDuration = (float) diffInMillis / (1000 * 60 * 60);

            tvCalculatedDuration.setText(String.format(Locale.getDefault(), "Total Sleep: %.1f hrs", finalSleepDuration));
            sharedPreferences.edit().putFloat("GLOBAL_SLEEP_DURATION", finalSleepDuration).apply();
        }
    }

    // ২৪ ঘণ্টা থেকে ১২ ঘণ্টার AM/PM ফরম্যাট করার মেথড
    private String formatTimeWithAMPM(int hour, int minute) {
        String amPm = (hour >= 12) ? "PM" : "AM";
        int hourIn12Format = (hour == 0 || hour == 12) ? 12 : hour % 12;
        return String.format(Locale.getDefault(), "%02d:%02d %s", hourIn12Format, minute, amPm);
    }

    private void setTrackingUI(boolean tracking) {
        if (tracking) {
            btnLiveTrack.setText("Wake Up (Stop)");
            btnLiveTrack.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#EF4444")));
            btnBedtime.setEnabled(false);
            btnWakeup.setEnabled(false);
        } else {
            btnLiveTrack.setText("Start Sleeping");
            btnLiveTrack.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#10B981")));
            btnBedtime.setEnabled(true);
            btnWakeup.setEnabled(true);
        }
    }

    // মেমোরি থেকে ডাটা রিস্টোর করার মেথড (App Destroy Safe)
    private void restoreTrackingState() {
        isTracking = sharedPreferences.getBoolean("IS_TRACKING", false);
        setTrackingUI(isTracking);

        // ১. ওয়ান-ট্যাপ ট্র্যাকিং এর স্ট্যাটাস রিস্টোর
        String savedLiveStatusStr = sharedPreferences.getString("SAVED_LIVE_STATUS_STR", "Not Tracking");
        tvLiveStatus.setText(savedLiveStatusStr);

        // ২. ম্যানুয়াল টাইম আওয়ার ও টেক্সট রিস্টোর
        bedHour = sharedPreferences.getInt("BED_HOUR", -1);
        bedMinute = sharedPreferences.getInt("BED_MINUTE", -1);
        wakeHour = sharedPreferences.getInt("WAKE_HOUR", -1);
        wakeMinute = sharedPreferences.getInt("WAKE_MINUTE", -1);

        String savedManualBedtimeStr = sharedPreferences.getString("SAVED_MANUAL_BEDTIME_STR", "Set Bedtime");
        String savedManualWakeupStr = sharedPreferences.getString("SAVED_MANUAL_WAKEUP_STR", "Set Wake-up");
        btnBedtime.setText(savedManualBedtimeStr);
        btnWakeup.setText(savedManualWakeupStr);

        // ৩. ফাইনাল ডিউরেশন রিস্টোর
        float savedDuration = sharedPreferences.getFloat("GLOBAL_SLEEP_DURATION", 0.0f);
        if (savedDuration > 0.0f) {
            finalSleepDuration = savedDuration;
            tvCalculatedDuration.setText(String.format(Locale.getDefault(), "Total Sleep: %.1f hrs", finalSleepDuration));
        }
    }
}