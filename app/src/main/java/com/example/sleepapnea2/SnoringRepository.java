package com.example.sleepapnea2;

import android.content.Context;
import android.util.Log;
import androidx.lifecycle.LiveData;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SnoringRepository {

    private static final String TAG = "SnoringRepository";

    private final Context           appContext;
    private final AppDatabaseSnoring db;
    private final SnoringEpisodeDao episodeDao;
    private final DailySummaryDao   summaryDao;
    private final ExecutorService   executor = Executors.newSingleThreadExecutor();

    public SnoringRepository(Context context) {
        appContext = context.getApplicationContext();
        db         = AppDatabaseSnoring.getInstance(appContext);
        episodeDao = db.episodeDao();
        summaryDao = db.summaryDao();
        // NOTE: AudioProcessor is now created fresh per analysis run (below), not held
        // as a field -- it owns a TFLite interpreter that it closes when done, and
        // reusing a closed interpreter across sessions was the root cause of the
        // "Interpreter not loaded" crash on a second night's analysis.
    }

    public void analyseRecording(
            String wavPath,
            long   recordingStartMs,
            String date,
            float  totalSleepDurationSec,
            AnalysisCallback callback) {

        executor.execute(() -> {
            File wavFile = new File(wavPath);
            AudioProcessor audioProcessor = new AudioProcessor(appContext);
            try {
                String sessionId = UUID.randomUUID().toString();

                // 1. Process and check for null
                SnoringAnalysisResult result = audioProcessor.processFile(
                        wavPath, recordingStartMs, sessionId, date);

                if (result == null) {
                    callback.onError("Processing returned no data.");
                    return;
                }

                // 2. Map to entities
                List<SnoringEpisode> episodes = mapToEntities(result.episodes, sessionId, date, recordingStartMs);

                // 3. Map summary (derived from the mapped entities, so intensity
                //    buckets/frequency/risk actually reflect what will be inserted)
                DailySummary summary = mapSummary(result.summary, episodes, date, totalSleepDurationSec);

                // 4. Replace this date's data atomically. Previously delete-for-date ran
                //    BEFORE processing, so a failure mid-analysis silently wiped that
                //    date's existing rows with nothing to replace them. Now delete+insert
                //    happen together, only once we know the new data is ready, and only
                //    the DB write can fail here (not model inference or file I/O).
                db.runInTransaction(() -> {
                    episodeDao.deleteForDate(date);
                    episodeDao.insertAll(episodes);
                    summaryDao.insert(summary);
                });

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
        s.totalEpisodes = (modelSummary != null) ? modelSummary.num_episodes : 0;
        s.totalSleepDurationSec = sleepDuration;
        s.frequencyPerHour = (modelSummary != null) ? modelSummary.snoring_frequency_per_hour : 0f;

        float totalSnoringSec = 0f;
        float highestConf = 0f;
        float lowestConf = 1f;
        float confSum = 0f;
        int high = 0, medium = 0, low = 0;

        for (SnoringEpisode ep : episodes) {
            totalSnoringSec += ep.durationSec;
            highestConf = Math.max(highestConf, ep.confidence);
            lowestConf = Math.min(lowestConf, ep.confidence);
            confSum += ep.confidence;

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

        float avgConfidence = !episodes.isEmpty() ? (confSum / episodes.size()) : 0f;
        s.riskScore = computeRiskScore(s.totalEpisodes, avgConfidence, s.frequencyPerHour,
                totalSnoringSec, sleepDuration);

        return s;
    }

    /**
     * Overall snoring risk, 0-100. Not a medical score -- a weighted blend of the four
     * factors your requirements called out, each normalized to 0-1 against a rough
     * "this is clearly bad" ceiling, then combined:
     *
     *   - episodesFactor : how many discrete episodes happened (30+/night -> maxed out)
     *   - intensityFactor: average model confidence across those episodes
     *   - frequencyFactor: episodes per hour (15+/hr -> maxed out)
     *   - durationFactor : fraction of total sleep time actually spent snoring
     *
     * Weights (episodes 30%, intensity 30%, frequency 25%, duration 15%) are a
     * reasonable starting point, not a clinical formula -- tune the ceilings/weights
     * once you have real session data to calibrate against.
     */
    static int computeRiskScore(int totalEpisodes, float avgConfidence, float frequencyPerHour,
                                 float totalSnoringSec, float totalSleepDurationSec) {
        float episodesFactor = clamp01(totalEpisodes / 30f);
        float intensityFactor = clamp01(avgConfidence);
        float frequencyFactor = clamp01(frequencyPerHour / 15f);
        float durationFactor = totalSleepDurationSec > 0f
                ? clamp01(totalSnoringSec / totalSleepDurationSec)
                : 0f;

        float score = (episodesFactor * 0.30f)
                     + (intensityFactor * 0.30f)
                     + (frequencyFactor * 0.25f)
                     + (durationFactor * 0.15f);

        int pct = Math.round(score * 100f);
        return Math.max(0, Math.min(100, pct));
    }

    private static float clamp01(float v) {
        if (v < 0f) return 0f;
        if (v > 1f) return 1f;
        return v;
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
            e.audioFilePath = ep.audio_file_path;

            e.intensity = SnoringEpisode.intensityFromConfidence(ep.confidence);
            e.intensityPercent = SnoringEpisode.percentFromConfidence(ep.confidence);

            list.add(e);
        }
        return list;
    }

    // ── LiveData queries ──────────────────────────

    public LiveData<List<SnoringEpisode>> getEpisodesForDate(String date) {
        return episodeDao.getEpisodesForDate(date);
    }

    /** Top 3 episodes by intensity for the timeline card. */
    public LiveData<List<SnoringEpisode>> getTopEpisodesForDate(String date) {
        return episodeDao.getTopEpisodesForDate(date);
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
