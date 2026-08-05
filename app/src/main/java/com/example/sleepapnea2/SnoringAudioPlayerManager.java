package com.example.sleepapnea2;

import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.IOException;

/**
 * App-wide singleton owning the single MediaPlayer used for snoring-clip playback.
 *
 * This is what actually guarantees "only one recording plays at a time; if another
 * recording is already playing, stop it first" -- a per-BottomSheet MediaPlayer
 * (the previous approach) can't enforce that once more than one sheet instance exists
 * at once. Every SnoringPlayerSheet talks to this manager instead of owning its own
 * MediaPlayer.
 */
public class SnoringAudioPlayerManager {

    private static final String TAG = "SnoringAudioPlayer";
    private static final long TICK_MS = 200;

    private static SnoringAudioPlayerManager instance;

    public static synchronized SnoringAudioPlayerManager getInstance() {
        if (instance == null) instance = new SnoringAudioPlayerManager();
        return instance;
    }

    private MediaPlayer mediaPlayer;
    private String currentPath;
    private Listener listener; // whichever sheet is currently visible/bound
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                if (listener != null) {
                    listener.onProgress(mediaPlayer.getCurrentPosition(), mediaPlayer.getDuration());
                }
                handler.postDelayed(this, TICK_MS);
            }
        }
    };

    private SnoringAudioPlayerManager() {}

    public interface Listener {
        void onProgress(int currentMs, int totalMs);
        void onCompleted();
        void onError(String message);
    }

    /** Binds the currently-visible player UI. Call from onViewCreated / onDestroyView. */
    public void setListener(Listener l) {
        this.listener = l;
    }

    public boolean isPlaying(String path) {
        return mediaPlayer != null && currentPath != null && currentPath.equals(path) && mediaPlayer.isPlaying();
    }

    public boolean isPrepared(String path) {
        return mediaPlayer != null && currentPath != null && currentPath.equals(path);
    }

    public int getDuration() {
        return mediaPlayer != null ? mediaPlayer.getDuration() : 0;
    }

    public int getCurrentPosition() {
        return mediaPlayer != null ? mediaPlayer.getCurrentPosition() : 0;
    }

    /** Loads and immediately plays a clip, stopping/releasing whatever was playing before. */
    public void play(String path) {
        stop(); // always stop any previous clip first

        mediaPlayer = new MediaPlayer();
        currentPath = path;
        try {
            mediaPlayer.setDataSource(path);
            mediaPlayer.setOnPreparedListener(mp -> {
                mp.start();
                handler.post(ticker);
            });
            mediaPlayer.setOnCompletionListener(mp -> {
                handler.removeCallbacks(ticker);
                if (listener != null) listener.onCompleted();
            });
            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                Log.e(TAG, "MediaPlayer error: what=" + what + " extra=" + extra);
                if (listener != null) listener.onError("Playback error.");
                return true;
            });
            mediaPlayer.prepareAsync();
        } catch (IOException e) {
            Log.e(TAG, "Failed to load clip: " + path, e);
            if (listener != null) listener.onError("Could not load recording.");
        }
    }

    public void pause() {
        if (mediaPlayer != null && mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            handler.removeCallbacks(ticker);
        }
    }

    public void resume() {
        if (mediaPlayer != null && !mediaPlayer.isPlaying()) {
            mediaPlayer.start();
            handler.post(ticker);
        }
    }

    public void seekTo(int ms) {
        if (mediaPlayer != null) mediaPlayer.seekTo(ms);
    }

    /** Stops playback and resets progress, per the "Stop" requirement. Releases the
     *  underlying MediaPlayer so it can't leak. */
    public void stop() {
        handler.removeCallbacks(ticker);
        if (mediaPlayer != null) {
            try {
                mediaPlayer.stop();
            } catch (IllegalStateException ignored) {
                // already stopped/released; safe to ignore
            }
            mediaPlayer.release();
            mediaPlayer = null;
        }
        currentPath = null;
    }
}
