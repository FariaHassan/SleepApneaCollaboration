package com.example.sleepapnea2;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;



/**
 * This did not exist in the original project. Recording was owned directly by
 * SleepDurationActivity (a plain field + background Thread), which means Android will
 * suspend/kill it once the screen locks or the app is backgrounded -- exactly what
 * happens the moment someone actually goes to sleep with the phone on the nightstand.
 *
 * This foreground Service keeps the mic recording alive for the whole night regardless
 * of the batch-vs-realtime analysis question -- it only owns "record continuously until
 * told to stop," which your batch pipeline still needs to actually get a full night's
 * WAV file to analyse in the morning.
 *
 * On stop, it writes the same SharedPreferences keys SnoringActivity.checkAndRunAnalysis()
 * already polls, so the rest of the batch pipeline needs no further changes.
 */
public class RecordingService extends Service {

    private static final String TAG = "RecordingService";
    private static final String CHANNEL_ID = "sleep_recording_channel";
    private static final int NOTIFICATION_ID = 42;

    public static final String ACTION_START = "com.example.sleepapnea2.action.START_RECORDING";
    public static final String ACTION_STOP = "com.example.sleepapnea2.action.STOP_RECORDING";
    public static final String EXTRA_WAV_PATH = "extra_wav_path";

    private final SleepRecorder recorder = new SleepRecorder();

    public static void start(Context context, String wavPath) {
        Intent intent = new Intent(context, RecordingService.class);
        intent.setAction(ACTION_START);
        intent.putExtra(EXTRA_WAV_PATH, wavPath);
        androidx.core.content.ContextCompat.startForegroundService(context, intent);
    }

    public static void stop(Context context) {
        Intent intent = new Intent(context, RecordingService.class);
        intent.setAction(ACTION_STOP);
        androidx.core.content.ContextCompat.startForegroundService(context, intent);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;

        if (ACTION_START.equals(intent.getAction())) {
            String wavPath = intent.getStringExtra(EXTRA_WAV_PATH);
            startForeground(NOTIFICATION_ID, buildNotification());

            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                Log.e(TAG, "RECORD_AUDIO not granted, stopping.");
                stopForeground(true);
                stopSelf();
                return START_NOT_STICKY;
            }

            if (!recorder.isRecording() && wavPath != null) {
                recorder.startRecording(wavPath);
                Log.d(TAG, "Foreground recording started: " + wavPath);
            }
            return START_STICKY; // if the system kills the process, try to come back

        } else if (ACTION_STOP.equals(intent.getAction())) {
            if (recorder.isRecording()) {
                SleepRecorder.StopResult result = recorder.stopRecording();

                SharedPreferences prefs = getSharedPreferences("SleepPrefs", MODE_PRIVATE);
                prefs.edit()
                        .putString("last_wav_path", result.wavPath)
                        .putLong("recording_start_ms", result.recordingStartMs)
                        .putFloat("sleep_duration_sec", result.durationSec)
                        .putBoolean("recording_ready", true)
                        .apply();

                Log.d(TAG, "Foreground recording stopped: " + result.wavPath + " (" + result.durationSec + "s)");
            }
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        return START_NOT_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null; // started service, not bound
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Sleep Recording", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Shows while the app is listening for snoring overnight.");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        Intent tapIntent = new Intent(this, SleepDurationActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        ? PendingIntent.FLAG_IMMUTABLE : 0));

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Listening for snoring")
                .setContentText("Recording your sleep. Tap to open.")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .setContentIntent(pendingIntent)
                .build();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (recorder.isRecording()) {
            recorder.stopRecording(); // safety net if the service is torn down unexpectedly
        }
    }
}
