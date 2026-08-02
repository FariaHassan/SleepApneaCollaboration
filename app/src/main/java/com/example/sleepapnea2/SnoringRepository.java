package com.example.sleepapnea2;
import com.example.sleepapnea2.SnoringAnalysisResult; // Ensure this is present
import com.example.sleepapnea2.AudioProcessor;
import android.content.Context;
import android.util.Log;
import androidx.lifecycle.LiveData;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// ... other imports

public class SnoringRepository {

    private static final String TAG = "SnoringRepository";

    private final SnoringEpisodeDao episodeDao;
    private final DailySummaryDao   summaryDao;
    private final AudioProcessor    audioProcessor;
    private final ExecutorService   executor = Executors.newSingleThreadExecutor();

    public SnoringRepository(Context context) {
        AppDatabaseSnoring db = AppDatabaseSnoring.getInstance(context);
        episodeDao     = db.episodeDao();
        summaryDao     = db.summaryDao();
        audioProcessor = new AudioProcessor(context);
    }

    public void analyseRecording(
            String wavPath,
            long   recordingStartMs,
            String date,
            float  totalSleepDurationSec,
            AnalysisCallback callback) {

        executor.execute(() -> {
            File wavFile = new File(wavPath);
            try {
                episodeDao.deleteForDate(date);
                String sessionId = UUID.randomUUID().toString();

                // 1. Process and check for null
                SnoringAnalysisResult result = audioProcessor.processFile(
                        wavPath, recordingStartMs, sessionId, date);

                if (result == null) {
                    callback.onError("Processing returned no data.");
                    return;
                }

                // 2. Map and Insert
                List<SnoringEpisode> episodes = mapToEntities(result.episodes, sessionId, date, recordingStartMs);
                episodeDao.insertAll(episodes);

                // 3. Map Summary
                DailySummary summary = mapSummary(result.summary, date, totalSleepDurationSec);
                summaryDao.insert(summary);

                callback.onComplete(episodes.size());

            } catch (Exception e) {
                Log.e(TAG, "Analysis failed", e);
                callback.onError(e.getMessage());
            } finally {
                if (wavFile.exists()) wavFile.delete();
            }
        });
    }

    private DailySummary mapSummary(SnoringAnalysisResult.Summary modelSummary, String date, float sleepDuration) {
        DailySummary s = new DailySummary();
        s.date = date;
        // Use safe handling for potential null summaries
        s.totalEpisodes = (modelSummary != null) ? modelSummary.num_episodes : 0;
        s.totalSleepDurationSec = sleepDuration;
        s.totalSnoringDurationSec = (modelSummary != null) ? modelSummary.total_duration_sec : 0f;
        s.avgEpisodeDurationSec = (modelSummary != null && modelSummary.num_episodes > 0)
                ? (modelSummary.total_duration_sec / modelSummary.num_episodes) : 0f;
        return s;
    }

    private List<SnoringEpisode> mapToEntities(List<SnoringAnalysisResult.Episode> modelEpisodes, String sessionId, String date, long startMs) {
        List<SnoringEpisode> list = new ArrayList<>();
        if (modelEpisodes == null) return list;

        for (SnoringAnalysisResult.Episode ep : modelEpisodes) {
            SnoringEpisode e = new SnoringEpisode();
            e.sessionId = sessionId;
            e.date = date;
            e.startTimeMs = startMs + (long)(ep.start_sec * 1000);
            e.endTimeMs = startMs + (long)(ep.end_sec * 1000);
            e.durationSec = ep.duration_sec;
            e.peakAmplitude = ep.peak_intensity_db;

            // Fixed: Actually calculate intensity to avoid null database fields
            e.intensity = SnoringEpisode.intensityFromConfidence(ep.peak_intensity_db);

            list.add(e);
        }
        return list;
    }

    // ... rest of the file (LiveData methods) ...


    // ── LiveData queries (Unchanged) ──────────────────────────

    public LiveData<List<SnoringEpisode>> getEpisodesForDate(String date) {
        return episodeDao.getEpisodesForDate(date);
    }

    public LiveData<DailySummary> getSummaryForDate(String date) {
        return summaryDao.getSummaryForDate(date);
    }

    public LiveData<List<DailySummary>> getLast7Days() {
        return summaryDao.getLast7Days();
    }

    public interface AnalysisCallback {
        void onComplete(int episodeCount);
        void onError(String message);
    }
}