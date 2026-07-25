package com.example.sleepapnea2;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;

import com.example.sleepapnea2.R;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import android.media.MediaPlayer;
import android.os.Handler;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;

public class SnoringPlayerSheet extends BottomSheetDialogFragment {

    // Keys for passing data from your activity
    public static final String ARG_TIME      = "time";       // e.g. "02:10"
    public static final String ARG_DURATION  = "duration";   // e.g. "1 min 24 sec"
    public static final String ARG_AVG_DB    = "avg_db";     // e.g. "58 dB avg"
    public static final String ARG_PEAK_DB   = "peak_db";    // e.g. "72 dB"
    public static final String ARG_SEVERITY  = "severity";   // "Mild" or "Strong"
    public static final String ARG_AUDIO_PATH = "audio_path";

    private boolean isPlaying = true;
    private MediaPlayer mediaPlayer;
    private Handler handler = new Handler();

    private Runnable seekUpdater = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                handler.postDelayed(this, 200);
            }
        }
    };

    // Static factory — call this from your activity to create the sheet
    public static SnoringPlayerSheet newInstance(
            String time,
            String duration,
            String avgDb,
            String peakDb,
            String severity,
            String audioPath) {

        SnoringPlayerSheet sheet = new SnoringPlayerSheet();

        Bundle args = new Bundle();
        args.putString(ARG_TIME, time);
        args.putString(ARG_DURATION, duration);
        args.putString(ARG_AVG_DB, avgDb);
        args.putString(ARG_PEAK_DB, peakDb);
        args.putString(ARG_SEVERITY, severity);
        args.putString(ARG_AUDIO_PATH, audioPath);

        sheet.setArguments(args);
        return sheet;
    }


    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_player, container, false);
    }

    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        Bundle args = getArguments();
        String time     = args != null ? args.getString(ARG_TIME,     "00:00") : "00:00";
        String duration = args != null ? args.getString(ARG_DURATION, "—")     : "—";
        String avgDb    = args != null ? args.getString(ARG_AVG_DB,   "—")     : "—";
        String peakDb   = args != null ? args.getString(ARG_PEAK_DB,  "—")     : "—";
        String severity = args != null ? args.getString(ARG_SEVERITY, "Mild") : "Mild";


        String audioPath = args != null
                ? args.getString(ARG_AUDIO_PATH, "")
                : "";

        // --- Bind views ---
        TextView tvTitle       = view.findViewById(R.id.tvEpisodeTitle);
        TextView tvSub         = view.findViewById(R.id.tvEpisodeSub);
        TextView tvSeverity    = view.findViewById(R.id.tvSeverityLabel);
        TextView tvPeak        = view.findViewById(R.id.tvPeakDb);
        TextView tvAvg         = view.findViewById(R.id.tvAvgDb);
        TextView tvType        = view.findViewById(R.id.tvType);
        TextView tvTotal       = view.findViewById(R.id.tvTotalTime);
        TextView btnClose      = view.findViewById(R.id.btnCloseSheet);
        ImageButton btnPlay    = view.findViewById(R.id.btnPlayPause);
        ImageButton btnRewind  = view.findViewById(R.id.btnRewind);
        ImageButton btnForward = view.findViewById(R.id.btnForward);
        SeekBar seekBar        = view.findViewById(R.id.seekBar);
        WaveformView waveform  = view.findViewById(R.id.waveformView);
        View badgeDot          = view.findViewById(R.id.badgeDot);
        ViewGroup badge        = view.findViewById(R.id.tvSeverityBadge);

        if (audioPath != null && !audioPath.isEmpty()) {

            File f = new File(audioPath);

            android.util.Log.d("PlayerSheet",
                    "Audio path: " + audioPath +
                            " exists=" + f.exists() +
                            " size=" + f.length());

            if (f.exists() && f.length() > 0) {

                try {

                    mediaPlayer = new MediaPlayer();
                    mediaPlayer.setDataSource(audioPath);
                    mediaPlayer.prepare();

                    mediaPlayer.start();
                    isPlaying = true;
                    btnPlay.setImageResource(R.drawable.ic_pause);

                    handler.post(seekUpdater);

                    mediaPlayer.setOnCompletionListener(mp -> {
                        isPlaying = false;
                        btnPlay.setImageResource(R.drawable.ic_play_circle);
                        handler.removeCallbacks(seekUpdater);
                        seekBar.setProgress(0);
                    });

                } catch (IOException e) {

                    android.util.Log.e("PlayerSheet",
                            "MediaPlayer failed: " + e.getMessage());

                    Toast.makeText(getContext(),
                            "Cannot play audio: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                }

            } else {

                Toast.makeText(getContext(),
                        "Audio clip not found. Re-run analysis to generate clips.",
                        Toast.LENGTH_LONG).show();

            }
        }

        // --- Populate static data ---
        tvTitle.setText("Episode at " + time);
        tvSub.setText("Duration: " + duration + "  ·  " + avgDb);
        tvSeverity.setText(severity + " snoring");
        tvPeak.setText(peakDb);
        tvAvg.setText(avgDb);
        tvType.setText(severity);
        tvTotal.setText(duration);

        // Severity color: yellow for Mild, red for Strong
        boolean isMild = severity.equalsIgnoreCase("Mild")
                || severity.equalsIgnoreCase("Low")
                || severity.equalsIgnoreCase("Medium");
        int color = isMild
                ? android.graphics.Color.parseColor("#FFCC66")
                : android.graphics.Color.parseColor("#FF6B6B");

        tvSeverity.setTextColor(color);
        tvType.setTextColor(color);

        // Badge background: swap drawable based on severity
        badge.setBackgroundResource(isMild
                ? R.drawable.badge_mild
                : R.drawable.badge_strong);

        // Dot color
        badgeDot.setBackgroundResource(isMild
                ? R.drawable.dot_mild
                : R.drawable.dot_strong);

        // Static waveform bars (replace with real audio data later)
        int[] staticBars = {14,22,18,30,26,38,34,44,40,52,48,44,50,46,38,
                42,36,28,32,24,30,26,20,24,18,22,16,20,14,18,
                22,26,30,28,32,36,40,38,44,42,48,44,40,36,30,
                26,20,16,12,14};
        waveform.setBars(staticBars, 38); // 38 = current progress %

        // --- Close button ---
        btnClose.setOnClickListener(v -> dismiss());

        // --- Play / Pause toggle ---
        btnPlay.setOnClickListener(v -> {

            if (mediaPlayer == null)
                return;

            if (mediaPlayer.isPlaying()) {

                mediaPlayer.pause();
                btnPlay.setImageResource(R.drawable.ic_play_circle);

            } else {

                mediaPlayer.start();
                btnPlay.setImageResource(R.drawable.ic_pause);

            }

        });



        // --- Seek bar ---
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                waveform.setProgress(progress);
                // TODO: seekTo((progress / 100f) * totalDurationMs)
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        // --- Rewind / Forward (±10 seconds — wire to MediaPlayer later) ---
        btnRewind.setOnClickListener(v -> {
            int current = seekBar.getProgress();
            seekBar.setProgress(Math.max(0, current - 10));
            // TODO: mediaPlayer.seekTo(mediaPlayer.getCurrentPosition() - 10000)
        });

        btnForward.setOnClickListener(v -> {
            int current = seekBar.getProgress();
            seekBar.setProgress(Math.min(100, current + 10));
            // TODO: mediaPlayer.seekTo(mediaPlayer.getCurrentPosition() + 10000)
        });
    }
    @Override
    public void onDestroyView() {
        super.onDestroyView();

        handler.removeCallbacks(seekUpdater);

        if (mediaPlayer != null) {
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }
}