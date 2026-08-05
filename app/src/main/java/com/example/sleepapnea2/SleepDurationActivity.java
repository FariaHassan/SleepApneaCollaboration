package com.example.sleepapnea2;

import android.Manifest;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.Calendar;
import java.util.Locale;

/**
 * Sleep duration tracker.
 *
 * Supports both:
 * 1. Audio recording via SleepRecorder (saves .wav for snoring analysis).
 * 2. Standalone app navigation OR result-returning flow (Insomnia Tracker integration).
 */
public class SleepDurationActivity extends AppCompatActivity {

    /** Int, minutes. Accepted on entry and returned on Confirm. */
    public static final String EXTRA_SLEEP_DURATION_MIN = "EXTRA_SLEEP_DURATION_MIN";

    private Button btnLiveTrack, btnBedtime, btnWakeup, btnConfirmSleep, btnResetSleep;
    private TextView tvLiveStatus, tvCalculatedDuration;

    // Manual Tracking Variables
    private int bedHour = -1, bedMinute = -1;
    private int wakeHour = -1, wakeMinute = -1;

    private float finalSleepDuration = 0.0f;
    private boolean isTracking = false;

    /** True when another screen (e.g. Insomnia_input) is waiting for a value back from us. */
    private boolean launchedForResult = false;

    private SharedPreferences sharedPreferences;
    // Recording now lives in RecordingService (a foreground service), not a raw
    // SleepRecorder field here. A field tied to this Activity gets killed by Android
    // once the screen locks or the app is backgrounded -- which is exactly what
    // happens the moment someone actually falls asleep. See RecordingService.java.

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sleep_duration);

        // Check if launched for result (e.g., from Insomnia screen)
        launchedForResult = getCallingActivity() != null;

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
        applyIncomingDuration();

        if (launchedForResult) {
            btnConfirmSleep.setText("Use This Duration");
        }

        // Request audio recording permission if not already granted
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO}, 100);
        }

        // Android 13+ requires an explicit runtime grant to show the foreground
        // recording notification; without it RecordingService still runs, it just
        // won't have a visible ongoing notification.
        if (android.os.Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
        }

        // --- 1. One-Tap Live Tracking & Audio Recording Logic ---
        btnLiveTrack.setOnClickListener(v -> {
            if (!isTracking) {
                long startTime = System.currentTimeMillis();

                Calendar cal = Calendar.getInstance();
                String liveBedtimeText = "Bedtime: " + formatTimeWithAMPM(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)) + " (Tracking...)";
                tvLiveStatus.setText(liveBedtimeText);

                // Saves WAV to app-private external storage (NOT cache dir -- cache can be
                // purged by Android under storage pressure mid-session, which would lose
                // the whole night's recording).
                String wavPath = getExternalFilesDir("sleep_recordings") + "/sleep_" + startTime + ".wav";
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_GRANTED) {
                    RecordingService.start(this, wavPath);
                } else {
                    ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, 100);
                    return;
                }

                sharedPreferences.edit()
                        .putLong("START_TIME", startTime)
                        .putBoolean("IS_TRACKING", true)
                        .putString("SAVED_LIVE_STATUS_STR", liveBedtimeText)
                        .putString("last_wav_path", wavPath)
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

                // Stop the foreground recording service. It writes last_wav_path /
                // recording_start_ms / sleep_duration_sec / recording_ready=true to
                // SharedPreferences itself once the recorder has actually finished
                // flushing the WAV file (see RecordingService#onStartCommand ACTION_STOP) --
                // SnoringActivity.checkAndRunAnalysis() picks those up when it next opens.
                RecordingService.stop(this);
                Toast.makeText(this, "✅ Sleep recorded! Check Snoring section for results.", Toast.LENGTH_LONG).show();

                isTracking = false;
                setTrackingUI(false);
            }
        });

        // --- 2. Manual Bedtime Picker ---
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

        // --- 3. Manual Wake-up Picker ---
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

        // --- 4. Reset Button Logic ---
        btnResetSleep.setOnClickListener(v -> {
            sharedPreferences.edit().clear().apply();

            bedHour = -1; bedMinute = -1;
            wakeHour = -1; wakeMinute = -1;
            finalSleepDuration = 0.0f;
            isTracking = false;

            tvLiveStatus.setText("Not Tracking");
            btnBedtime.setText("Set Bedtime");
            btnWakeup.setText("Set Wake-up");
            tvCalculatedDuration.setText("Total Sleep: 0.0 hrs");
            setTrackingUI(false);

            Toast.makeText(this, "All sleep tracking data cleared!", Toast.LENGTH_SHORT).show();
        });

        // --- 5. Proceed / Confirm Button Logic ---
        btnConfirmSleep.setOnClickListener(v -> {
            if (finalSleepDuration <= 0.0f) {
                Toast.makeText(this, "Please track live or input manual sleep hours first!", Toast.LENGTH_SHORT).show();
                return;
            }

            // Always sync the global value
            sharedPreferences.edit()
                    .putFloat("GLOBAL_SLEEP_DURATION", finalSleepDuration)
                    .apply();

            if (launchedForResult) {
                // Pass value back to caller (e.g. Insomnia_input)
                Intent data = new Intent();
                data.putExtra(EXTRA_SLEEP_DURATION_MIN, Math.round(finalSleepDuration * 60f));
                setResult(RESULT_OK, data);
                finish();
                return;
            }

            Toast.makeText(this, "Sleep data synced successfully!", Toast.LENGTH_SHORT).show();

            Intent intent = new Intent(SleepDurationActivity.this, Dashboard.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
    }

    /**
     * Honour a duration handed to us by the caller (e.g., Insomnia_input form).
     */
    private void applyIncomingDuration() {
        int incomingMinutes = getIntent().getIntExtra(EXTRA_SLEEP_DURATION_MIN, -1);
        if (incomingMinutes > 0) {
            finalSleepDuration = incomingMinutes / 60f;
            tvCalculatedDuration.setText(String.format(Locale.getDefault(),
                    "Total Sleep: %.1f hrs", finalSleepDuration));
        }
    }

    private void calculateManualDuration() {
        if (bedHour != -1 && wakeHour != -1) {
            Calendar bedCal = Calendar.getInstance();
            bedCal.set(Calendar.HOUR_OF_DAY, bedHour);
            bedCal.set(Calendar.MINUTE, bedMinute);
            bedCal.set(Calendar.SECOND, 0);

            Calendar wakeCal = Calendar.getInstance();
            wakeCal.set(Calendar.HOUR_OF_DAY, wakeHour);
            wakeCal.set(Calendar.MINUTE, wakeMinute);
            wakeCal.set(Calendar.SECOND, 0);

            if (!wakeCal.after(bedCal)) {
                wakeCal.add(Calendar.DATE, 1);
            }

            long diffInMillis = wakeCal.getTimeInMillis() - bedCal.getTimeInMillis();
            finalSleepDuration = (float) diffInMillis / (1000 * 60 * 60);

            tvCalculatedDuration.setText(String.format(Locale.getDefault(), "Total Sleep: %.1f hrs", finalSleepDuration));
            sharedPreferences.edit().putFloat("GLOBAL_SLEEP_DURATION", finalSleepDuration).apply();
        }
    }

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

    private void restoreTrackingState() {
        isTracking = sharedPreferences.getBoolean("IS_TRACKING", false);
        setTrackingUI(isTracking);

        String savedLiveStatusStr = sharedPreferences.getString("SAVED_LIVE_STATUS_STR", "Not Tracking");
        tvLiveStatus.setText(savedLiveStatusStr);

        bedHour = sharedPreferences.getInt("BED_HOUR", -1);
        bedMinute = sharedPreferences.getInt("BED_MINUTE", -1);
        wakeHour = sharedPreferences.getInt("WAKE_HOUR", -1);
        wakeMinute = sharedPreferences.getInt("WAKE_MINUTE", -1);

        String savedManualBedtimeStr = sharedPreferences.getString("SAVED_MANUAL_BEDTIME_STR", "Set Bedtime");
        String savedManualWakeupStr = sharedPreferences.getString("SAVED_MANUAL_WAKEUP_STR", "Set Wake-up");
        btnBedtime.setText(savedManualBedtimeStr);
        btnWakeup.setText(savedManualWakeupStr);

        float savedDuration = sharedPreferences.getFloat("GLOBAL_SLEEP_DURATION", 0.0f);
        if (savedDuration > 0.0f) {
            finalSleepDuration = savedDuration;
            tvCalculatedDuration.setText(String.format(Locale.getDefault(), "Total Sleep: %.1f hrs", finalSleepDuration));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 100 && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Microphone permission granted. Tap Start Sleeping again.", Toast.LENGTH_SHORT).show();
        }
    }
}