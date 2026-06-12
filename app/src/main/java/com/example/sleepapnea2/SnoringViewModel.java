package com.example.sleepapnea2;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.*;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SnoringViewModel extends AndroidViewModel {

    private final SnoringRepository repository;

    // Today's date
    private final String today = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            .format(new Date());

    // LiveData exposed to UI
    public final LiveData<List<SnoringEpisode>> todayEpisodes;
    public final LiveData<DailySummary>         todaySummary;
    public final LiveData<List<DailySummary>>   last7Days;

    // Analysis state
    private final MutableLiveData<AnalysisState> analysisState = new MutableLiveData<>();

    public SnoringViewModel(@NonNull Application application) {
        super(application);
        repository     = new SnoringRepository(application);
        todayEpisodes  = repository.getEpisodesForDate(today);
        todaySummary   = repository.getSummaryForDate(today);
        last7Days      = repository.getLast7Days();
    }

    // ── Trigger analysis ────────────────────────────────────────

    public void analyseRecording(String wavPath, long recordingStartMs, float sleepDurationSec) {
        analysisState.setValue(AnalysisState.LOADING);
        repository.analyseRecording(
                wavPath,
                recordingStartMs,
                today,
                sleepDurationSec,
                new SnoringRepository.AnalysisCallback() {
                    @Override public void onComplete(int count) {
                        analysisState.postValue(AnalysisState.SUCCESS);
                    }
                    @Override public void onError(String message) {
                        analysisState.postValue(AnalysisState.ERROR);
                    }
                }
        );
    }

    public LiveData<AnalysisState> getAnalysisState() { return analysisState; }

    // ── Comparison helpers ───────────────────────────────────────

    /**
     * Returns a ComparisonResult comparing yesterday vs today.
     * Observes last7Days LiveData; call this inside an observer.
     */
    public ComparisonResult buildComparison(List<DailySummary> last7) {
        if (last7 == null || last7.size() < 2) return null;
        DailySummary todayData     = last7.get(0);
        DailySummary yesterdayData = last7.get(1);

        ComparisonResult result = new ComparisonResult();
        result.todayHigh     = todayData.highEpisodes;
        result.todayMedium   = todayData.mediumEpisodes;
        result.todayLow      = todayData.lowEpisodes;
        result.yesterdayHigh = yesterdayData.highEpisodes;
        result.yesterdayMedium = yesterdayData.mediumEpisodes;
        result.yesterdayLow  = yesterdayData.lowEpisodes;

        if (yesterdayData.totalEpisodes > 0) {
            float diff = todayData.totalEpisodes - yesterdayData.totalEpisodes;
            result.changePercent = (diff / yesterdayData.totalEpisodes) * 100f;
            result.improved = diff < 0;
        }

        return result;
    }

    // ── Inner classes ────────────────────────────────────────────

    public enum AnalysisState { LOADING, SUCCESS, ERROR }

    public static class ComparisonResult {
        public int   todayHigh, todayMedium, todayLow;
        public int   yesterdayHigh, yesterdayMedium, yesterdayLow;
        public float changePercent;
        public boolean improved;
    }
}
