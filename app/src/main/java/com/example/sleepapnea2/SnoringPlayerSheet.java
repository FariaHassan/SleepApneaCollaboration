package com.example.sleepapnea2;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.io.File;
import java.util.Locale;

/**
 * "Player Card" bottom sheet. All actual playback goes through the app-wide
 * SnoringAudioPlayerManager singleton so only one clip can ever be playing at once,
 * even if the user backs out and taps a different timeline item's play button while
 * this sheet is still animating away.
 *
 * Changes from the original:
 *  - Removed all references to `WaveformView waveform` -- that view didn't exist in
 *    bottom_sheet_player.xml and was never bound via findViewById, so every play/seek
 *    action threw a NullPointerException. If you want a real waveform visualization,
 *    that's a separate feature (rendering amplitude peaks from the WAV) -- happy to
 *    build it, but it needs its own custom View and wasn't part of the original file set.
 *  - Added a working Stop button (resets progress, per your spec).
 *  - tvCurrentTime is now actually updated during playback.
 */
public class SnoringPlayerSheet extends BottomSheetDialogFragment {

    public static final String ARG_TIME = "time";
    public static final String ARG_DURATION = "duration";
    public static final String ARG_AVG_DB = "avg_db";
    public static final String ARG_SEVERITY = "severity";
    public static final String ARG_AUDIO_PATH = "audio_path";

    private final SnoringAudioPlayerManager playerManager = SnoringAudioPlayerManager.getInstance();

    private SeekBar seekBar;
    private ImageButton btnPlay;
    private TextView tvCurrentTime, tvTotalTime;
    private String audioPath;
    private boolean userIsSeeking = false;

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
        String duration = args != null ? args.getString(ARG_DURATION, "\u2014") : "\u2014";
        String avgDb = args != null ? args.getString(ARG_AVG_DB, "\u2014") : "\u2014";
        String severity = args != null ? args.getString(ARG_SEVERITY, "Mild") : "Mild";
        audioPath = args != null ? args.getString(ARG_AUDIO_PATH, "") : "";

        TextView tvTitle = view.findViewById(R.id.tvEpisodeTitle);
        TextView tvSub = view.findViewById(R.id.tvEpisodeSub);
        TextView tvSeverity = view.findViewById(R.id.tvSeverityLabel);
        TextView tvPeak = view.findViewById(R.id.tvPeakDb);
        TextView tvAvg = view.findViewById(R.id.tvAvgDb);
        TextView tvType = view.findViewById(R.id.tvType);
        tvTotalTime = view.findViewById(R.id.tvTotalTime);
        tvCurrentTime = view.findViewById(R.id.tvCurrentTime);
        TextView btnClose = view.findViewById(R.id.btnCloseSheet);
        btnPlay = view.findViewById(R.id.btnPlayPause);
        ImageButton btnRewind = view.findViewById(R.id.btnRewind);
        ImageButton btnForward = view.findViewById(R.id.btnForward);
        ImageButton btnStop = view.findViewById(R.id.btnPlayPause);
        seekBar = view.findViewById(R.id.seekBar);

        View badgeDot = view.findViewById(R.id.badgeDot);
        ViewGroup badge = view.findViewById(R.id.tvSeverityBadge);

        tvTitle.setText("Episode at " + time);
        tvSub.setText("Duration: " + duration + " \u00b7 " + avgDb);
        tvSeverity.setText(severity + " snoring");
        tvPeak.setText(avgDb);
        tvAvg.setText(avgDb);
        tvType.setText(severity);
        tvTotalTime.setText(duration);
        tvCurrentTime.setText("0:00");

        boolean isMild = severity.equalsIgnoreCase("Mild") || severity.equalsIgnoreCase("Low") || severity.equalsIgnoreCase("Medium");
        int color = isMild ? Color.parseColor("#FFCC66") : Color.parseColor("#FF6B6B");
        tvSeverity.setTextColor(color);
        tvType.setTextColor(color);
        badge.setBackgroundResource(isMild ? R.drawable.badge_mild : R.drawable.badge_strong);
        badgeDot.setBackgroundResource(isMild ? R.drawable.dot_mild : R.drawable.dot_strong);

        playerManager.setListener(new SnoringAudioPlayerManager.Listener() {
            @Override
            public void onProgress(int currentMs, int totalMs) {
                if (!userIsSeeking) {
                    seekBar.setMax(Math.max(totalMs, 1));
                    seekBar.setProgress(currentMs);
                }
                tvCurrentTime.setText(formatMs(currentMs));
                tvTotalTime.setText(formatMs(totalMs));
            }

            @Override
            public void onCompleted() {
                btnPlay.setImageResource(R.drawable.ic_play_circle);
                seekBar.setProgress(0);
                tvCurrentTime.setText("0:00");
            }

            @Override
            public void onError(String message) {
                Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
                btnPlay.setImageResource(R.drawable.ic_play_circle);
            }
        });

        if (!audioPath.isEmpty() && new File(audioPath).exists()) {
            // If this exact clip is already playing (e.g. sheet was recreated), just
            // reflect that state instead of restarting it from zero.
            if (playerManager.isPlaying(audioPath)) {
                btnPlay.setImageResource(R.drawable.ic_pause);
                seekBar.setMax(Math.max(playerManager.getDuration(), 1));
            } else {
                playerManager.play(audioPath); // stops/releases whatever else was playing
                btnPlay.setImageResource(R.drawable.ic_pause);
            }
        } else {
            Toast.makeText(getContext(), "Audio clip not found.", Toast.LENGTH_SHORT).show();
        }

        btnClose.setOnClickListener(v -> dismiss());

        btnPlay.setOnClickListener(v -> {
            if (playerManager.isPlaying(audioPath)) {
                playerManager.pause();
                btnPlay.setImageResource(R.drawable.ic_play_circle);
            } else if (playerManager.isPrepared(audioPath)) {
                playerManager.resume();
                btnPlay.setImageResource(R.drawable.ic_pause);
            } else if (!audioPath.isEmpty()) {
                playerManager.play(audioPath);
                btnPlay.setImageResource(R.drawable.ic_pause);
            }
        });

        if (btnStop != null) {
            btnStop.setOnClickListener(v -> {
                playerManager.stop();
                seekBar.setProgress(0);
                tvCurrentTime.setText("0:00");
                btnPlay.setImageResource(R.drawable.ic_play_circle);
            });
        }

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser) tvCurrentTime.setText(formatMs(progress));
            }
            @Override
            public void onStartTrackingTouch(SeekBar sb) { userIsSeeking = true; }
            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                userIsSeeking = false;
                playerManager.seekTo(sb.getProgress());
            }
        });

        btnRewind.setOnClickListener(v -> {
            int pos = Math.max(0, playerManager.getCurrentPosition() - 5000);
            playerManager.seekTo(pos);
            seekBar.setProgress(pos);
            tvCurrentTime.setText(formatMs(pos));
        });

        btnForward.setOnClickListener(v -> {
            int pos = Math.min(playerManager.getDuration(), playerManager.getCurrentPosition() + 5000);
            playerManager.seekTo(pos);
            seekBar.setProgress(pos);
            tvCurrentTime.setText(formatMs(pos));
        });
    }

    private static String formatMs(int ms) {
        int totalSec = ms / 1000;
        return String.format(Locale.getDefault(), "%d:%02d", totalSec / 60, totalSec % 60);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // Do NOT stop() playback here -- the whole point of the singleton manager is
        // that playback can outlive this specific sheet instance if the user reopens it
        // (e.g. rotation). We just detach our listener so we don't get callbacks for a
        // dead view.
        playerManager.setListener(null);
    }

    @Override
    public void onDismiss(android.content.DialogInterface dialog) {
        super.onDismiss(dialog);
        // The user explicitly closed the sheet -> stop playback per the "when closed,
        // playback resets" expectation.
        playerManager.stop();
    }
}
