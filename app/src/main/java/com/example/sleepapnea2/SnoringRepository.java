package com.example.sleepapnea2;

import android.content.Context;
import android.util.Log;
import androidx.lifecycle.LiveData;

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
     *
     * @param wavPath          path to WAV file
     * @param recordingStartMs epoch ms when recording started
     * @param date             "yyyy-MM-dd"
     * @param callback         called on completion with episode count
     */
    public void analyseRecording(
            String wavPath,
            long   recordingStartMs,
            String date,
            float  totalSleepDurationSec,
            AnalysisCallback callback) {

        executor.execute(() -> {
            try {
                // ── ADD THESE 2 LINES ────────────────────────────────
                episodeDao.deleteForDate(date);   // clear old data for today

                // ─────────────────────────────────────────────────────

                String sessionId = UUID.randomUUID().toString();
                List<SnoringEpisode> episodes = audioProcessor.processFile(
                        wavPath, recordingStartMs, sessionId, date);

                episodeDao.insertAll(episodes);
                DailySummary summary = buildSummary(episodes, date, totalSleepDurationSec);
                summaryDao.insert(summary);

                // ── ADD THIS LINE ─────────────────────────────────────
                new java.io.File(wavPath).delete(); // delete WAV after analysis
                // ─────────────────────────────────────────────────────

                callback.onComplete(episodes.size());
            } catch (Exception e) {
                Log.e(TAG, "Analysis failed", e);
                callback.onError(e.getMessage());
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

        if (episodes.isEmpty()) return s;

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

            switch (ep.intensity) {
                case "High":   high++;   break;
                case "Medium": medium++; break;
                default:       low++;    break;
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
        s.shortestEpisodeSec        = shortestSec == Float.MAX_VALUE ? 0 : shortestSec;
        s.shortestEpisodePath       = shortestPath;

        return s;
    }

    public interface AnalysisCallback {
        void onComplete(int episodeCount);
        void onError(String message);
    }
}
