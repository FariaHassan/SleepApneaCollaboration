package com.example.sleepapnea2;

import android.content.Context;
import android.util.Log;
import androidx.lifecycle.LiveData;

import java.io.File;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SnoringRepository {

    private static final String TAG = "SnoringRepository";

    private final SnoringEpisodeDao episodeDao;
    private final DailySummaryDao   summaryDao;
    private final AudioProcessor    audioProcessor;
    private final ExecutorService   executor = Executors.newSingleThreadExecutor();

    public SnoringRepository(Context context) {
        AppDatabaseSnoring db   = AppDatabaseSnoring.getInstance(context);
        episodeDao       = db.episodeDao();
        summaryDao       = db.summaryDao();
        audioProcessor   = new AudioProcessor(context);
    }

    // ── Process a recording ─────────────────────────────────────

    /**
     * Full pipeline:
     * 1. Run TFLite inference on WAV file → detect episodes
     * 2. Save each episode (with audio clip) to Room
     * 3. Compute and save DailySummary
     * 4. Ensure WAV file cleanup in all scenarios
     *
     * @param wavPath               path to WAV file
     * @param recordingStartMs      epoch ms when recording started
     * @param date                  "yyyy-MM-dd"
     * @param totalSleepDurationSec duration of sleep in seconds
     * @param callback              called on completion with episode count
     */
    public void analyseRecording(
            String wavPath,
            long   recordingStartMs,
            String date,
            float  totalSleepDurationSec,
            AnalysisCallback callback) {

        executor.execute(() -> {
            File wavFile = new File(wavPath);
            try {
                // Clear old data for today before analyzing new recording
                episodeDao.deleteForDate(date);

                String sessionId = UUID.randomUUID().toString();
                List<SnoringEpisode> episodes = audioProcessor.processFile(
                        wavPath, recordingStartMs, sessionId, date);

                episodeDao.insertAll(episodes);
                DailySummary summary = buildSummary(episodes, date, totalSleepDurationSec);
                summaryDao.insert(summary);

                callback.onComplete(episodes.size());
            } catch (Exception e) {
                Log.e(TAG, "Analysis failed", e);
                callback.onError(e.getMessage());
            } finally {
                // Guaranteed cleanup regardless of success or exception
                if (wavFile.exists()) {
                    boolean deleted = wavFile.delete();
                    if (!deleted) {
                        Log.w(TAG, "Failed to delete temporary audio file at: " + wavPath);
                    }
                }
            }
        });
    }

    // ── LiveData queries ────────────────────────────────────────

    public LiveData<List<SnoringEpisode>> getEpisodesForDate(String date) {
        return episodeDao.getEpisodesForDate(date);
    }

    public LiveData<DailySummary> getSummaryForDate(String date) {
        return summaryDao.getSummaryForDate(date);
    }

    public LiveData<List<DailySummary>> getLast7Days() {
        return summaryDao.getLast7Days();
    }

    // ── Summary builder ─────────────────────────────────────────

    private DailySummary buildSummary(
            List<SnoringEpisode> episodes,
            String date,
            float sleepDurationSec) {

        DailySummary s = new DailySummary();
        s.date                 = date;
        s.totalEpisodes        = episodes.size();
        s.totalSleepDurationSec = sleepDurationSec;

        if (episodes == null || episodes.isEmpty()) return s;

        float totalDur = 0, totalConf = 0;
        float maxConf = 0, minConf = 1f;
        float longestSec = 0, shortestSec = Float.MAX_VALUE;
        String longestPath = null, shortestPath = null;
        int high = 0, medium = 0, low = 0;

        for (SnoringEpisode ep : episodes) {
            totalDur  += ep.durationSec;
            totalConf += ep.confidence;

            if (ep.confidence > maxConf) { maxConf = ep.confidence; }
            if (ep.confidence < minConf) { minConf = ep.confidence; }

            if (ep.durationSec > longestSec) {
                longestSec  = ep.durationSec;
                longestPath = ep.audioFilePath;
            }
            if (ep.durationSec < shortestSec) {
                shortestSec  = ep.durationSec;
                shortestPath = ep.audioFilePath;
            }

            // Intensity handling with null safety
            String intensity = ep.intensity != null ? ep.intensity.toLowerCase() : "low";
            switch (intensity) {
                case "high":
                    high++;
                    break;
                case "medium":
                    medium++;
                    break;
                case "low":
                default:
                    low++;
                    break;
            }
        }

        s.highEpisodes              = high;
        s.mediumEpisodes            = medium;
        s.lowEpisodes               = low;
        s.totalSnoringDurationSec   = totalDur;
        s.avgEpisodeDurationSec     = totalDur / episodes.size();
        s.highestConfidence         = maxConf;
        s.lowestConfidence          = minConf;
        s.longestEpisodeSec         = longestSec;
        s.longestEpisodePath        = longestPath;
        s.shortestEpisodeSec        = (shortestSec == Float.MAX_VALUE) ? 0f : shortestSec;
        s.shortestEpisodePath       = shortestPath;

        return s;
    }

    public interface AnalysisCallback {
        void onComplete(int episodeCount);
        void onError(String message);
    }
}