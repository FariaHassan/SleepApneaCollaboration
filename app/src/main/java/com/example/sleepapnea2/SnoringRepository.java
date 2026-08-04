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

                // 3. Map Summary (derived from the mapped entities, so intensity
                //    buckets and frequency actually reflect what was inserted)
                DailySummary summary = mapSummary(result.summary, episodes, date, totalSleepDurationSec);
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

    private DailySummary mapSummary(SnoringAnalysisResult.Summary modelSummary,
                                     List<SnoringEpisode> episodes,
                                     String date, float sleepDuration) {
        DailySummary s = new DailySummary();
        s.date = date;
        // Use safe handling for potential null summaries
        s.totalEpisodes = (modelSummary != null) ? modelSummary.num_episodes : 0;
        s.totalSleepDurationSec = sleepDuration;
        s.frequencyPerHour = (modelSummary != null) ? modelSummary.snoring_frequency_per_hour : 0f;

        // total_duration_sec on the model summary is the *recording* length, not
        // time spent snoring -- sum actual episode durations for that.
        float totalSnoringSec = 0f;
        float highestConf = 0f;
        float lowestConf = 1f;
        int high = 0, medium = 0, low = 0;

        for (SnoringEpisode ep : episodes) {
            totalSnoringSec += ep.durationSec;
            highestConf = Math.max(highestConf, ep.confidence);
            lowestConf = Math.min(lowestConf, ep.confidence);

            if ("High".equals(ep.intensity)) high++;
            else if ("Medium".equals(ep.intensity)) medium++;
            else low++;
        }

        s.totalSnoringDurationSec = totalSnoringSec;
        s.highEpisodes = high;
        s.mediumEpisodes = medium;
        s.lowEpisodes = low;
        s.avgEpisodeDurationSec = !episodes.isEmpty() ? (totalSnoringSec / episodes.size()) : 0f;
        s.highestConfidence = !episodes.isEmpty() ? highestConf : 0f;
        s.lowestConfidence = !episodes.isEmpty() ? lowestConf : 0f;

        SnoringEpisode longest = null, shortest = null;
        for (SnoringEpisode ep : episodes) {
            if (longest == null || ep.durationSec > longest.durationSec) longest = ep;
            if (shortest == null || ep.durationSec < shortest.durationSec) shortest = ep;
        }
        if (longest != null) {
            s.longestEpisodePath = longest.audioFilePath;
            s.longestEpisodeSec = longest.durationSec;
        }
        if (shortest != null) {
            s.shortestEpisodePath = shortest.audioFilePath;
            s.shortestEpisodeSec = shortest.durationSec;
        }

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
            e.avgAmplitude = ep.avg_intensity_db;
            e.confidence = ep.confidence;

            // intensityFromConfidence() expects the 0-1 model confidence, not a dB value
            e.intensity = SnoringEpisode.intensityFromConfidence(ep.confidence);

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