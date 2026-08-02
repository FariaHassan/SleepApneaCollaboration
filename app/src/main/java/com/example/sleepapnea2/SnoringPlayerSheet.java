package com.example.sleepapnea2;

import android.graphics.Color;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.io.File;
import java.io.IOException;

public class SnoringPlayerSheet extends BottomSheetDialogFragment {

    // Keys for arguments
    public static final String ARG_TIME = "time";
    public static final String ARG_DURATION = "duration";
    public static final String ARG_AVG_DB = "avg_db";
    public static final String ARG_SEVERITY = "severity";
    public static final String ARG_AUDIO_PATH = "audio_path";

    private MediaPlayer mediaPlayer;
    private Handler handler = new Handler();
    private Runnable seekUpdater;

    // Views
    private SeekBar seekBar;
    private WaveformView waveform;
    private ImageButton btnPlay;

    public static SnoringPlayerSheet newInstance(String time, String duration, String avgDb, String severity, String audioPath) {
        SnoringPlayerSheet sheet = new SnoringPlayerSheet();
        Bundle args = new Bundle();
        args.putString(ARG_TIME, time);
        args.putString(ARG_DURATION, duration);
        args.putString(ARG_AVG_DB, avgDb);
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
        String time = args != null ? args.getString(ARG_TIME, "00:00") : "00:00";
        String duration = args != null ? args.getString(ARG_DURATION, "—") : "—";
        String avgDb = args != null ? args.getString(ARG_AVG_DB, "—") : "—";
        String severity = args != null ? args.getString(ARG_SEVERITY, "Mild") : "Mild";
        String audioPath = args != null ? args.getString(ARG_AUDIO_PATH, "") : "";

        // Bind Views
        TextView tvTitle = view.findViewById(R.id.tvEpisodeTitle);
        TextView tvSub = view.findViewById(R.id.tvEpisodeSub);
        TextView tvSeverity = view.findViewById(R.id.tvSeverityLabel);
        TextView tvPeak = view.findViewById(R.id.tvPeakDb);
        TextView tvAvg = view.findViewById(R.id.tvAvgDb);
        TextView tvType = view.findViewById(R.id.tvType);
        TextView tvTotal = view.findViewById(R.id.tvTotalTime);
        TextView btnClose = view.findViewById(R.id.btnCloseSheet);
        btnPlay = view.findViewById(R.id.btnPlayPause);
        ImageButton btnRewind = view.findViewById(R.id.btnRewind);
        ImageButton btnForward = view.findViewById(R.id.btnForward);
        seekBar = view.findViewById(R.id.seekBar);

        View badgeDot = view.findViewById(R.id.badgeDot);
        ViewGroup badge = view.findViewById(R.id.tvSeverityBadge);

        // Populate Data
        tvTitle.setText("Episode at " + time);
        tvSub.setText("Duration: " + duration + " · " + avgDb);
        tvSeverity.setText(severity + " snoring");
        tvPeak.setText(avgDb);
        tvAvg.setText(avgDb);
        tvType.setText(severity);
        tvTotal.setText(duration);

        boolean isMild = severity.equalsIgnoreCase("Mild") || severity.equalsIgnoreCase("Low") || severity.equalsIgnoreCase("Medium");
        int color = isMild ? Color.parseColor("#FFCC66") : Color.parseColor("#FF6B6B");
        tvSeverity.setTextColor(color);
        tvType.setTextColor(color);
        badge.setBackgroundResource(isMild ? R.drawable.badge_mild : R.drawable.badge_strong);
        badgeDot.setBackgroundResource(isMild ? R.drawable.dot_mild : R.drawable.dot_strong);

        // Setup Media Player
        if (!audioPath.isEmpty() && new File(audioPath).exists()) {
            setupPlayer(audioPath);
        } else {
            Toast.makeText(getContext(), "Audio clip not found.", Toast.LENGTH_SHORT).show();
        }

        // Listeners
        btnClose.setOnClickListener(v -> dismiss());

        btnPlay.setOnClickListener(v -> {
            if (mediaPlayer == null) return;
            if (mediaPlayer.isPlaying()) {
                mediaPlayer.pause();
                btnPlay.setImageResource(R.drawable.ic_play_circle);
            } else {
                mediaPlayer.start();
                btnPlay.setImageResource(R.drawable.ic_pause);
            }
        });

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && mediaPlayer != null) {
                    mediaPlayer.seekTo(progress);
                    waveform.setProgress((int) (((float) progress / mediaPlayer.getDuration()) * 100));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { handler.removeCallbacks(seekUpdater); }
            @Override public void onStopTrackingTouch(SeekBar sb) { handler.post(seekUpdater); }
        });

        btnRewind.setOnClickListener(v -> {
            if (mediaPlayer != null) {
                int pos = Math.max(0, mediaPlayer.getCurrentPosition() - 10000);
                mediaPlayer.seekTo(pos);
                seekBar.setProgress(pos);
            }
        });

        btnForward.setOnClickListener(v -> {
            if (mediaPlayer != null) {
                int pos = Math.min(mediaPlayer.getDuration(), mediaPlayer.getCurrentPosition() + 10000);
                mediaPlayer.seekTo(pos);
                seekBar.setProgress(pos);
            }
        });
    }

    private void setupPlayer(String path) {
        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(path);
            mediaPlayer.prepare();
            seekBar.setMax(mediaPlayer.getDuration());

            mediaPlayer.start();
            btnPlay.setImageResource(R.drawable.ic_pause);

            seekUpdater = new Runnable() {
                @Override
                public void run() {
                    if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                        int pos = mediaPlayer.getCurrentPosition();
                        seekBar.setProgress(pos);
                        waveform.setProgress((int) (((float) pos / mediaPlayer.getDuration()) * 100));
                        handler.postDelayed(this, 100);
                    }
                }
            };
            handler.post(seekUpdater);

            mediaPlayer.setOnCompletionListener(mp -> {
                btnPlay.setImageResource(R.drawable.ic_play_circle);
                seekBar.setProgress(0);
                waveform.setProgress(0);
            });
        } catch (IOException e) {
            e.printStackTrace();
        }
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