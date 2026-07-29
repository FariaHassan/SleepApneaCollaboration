package com.example.sleepapnea2;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.*;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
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
     * Checks explicitly that last7.get(1) corresponds to yesterday's date.
     */
    public ComparisonResult buildComparison(List<DailySummary> last7) {
        if (last7 == null || last7.size() < 2) return null;

        DailySummary todayData     = last7.get(0);
        DailySummary yesterdayData = last7.get(1);

        // Verify that yesterdayData is strictly the consecutive calendar day before todayData
        if (!isConsecutiveYesterday(todayData.date, yesterdayData.date)) {
            return null; // Skipped day detected; safe to abort comparison
        }

        ComparisonResult result = new ComparisonResult();
        result.todayHigh       = todayData.highEpisodes;
        result.todayMedium     = todayData.mediumEpisodes;
        result.todayLow        = todayData.lowEpisodes;
        result.yesterdayHigh   = yesterdayData.highEpisodes;
        result.yesterdayMedium = yesterdayData.mediumEpisodes;
        result.yesterdayLow    = yesterdayData.lowEpisodes;

        if (yesterdayData.totalEpisodes > 0) {
            float diff = todayData.totalEpisodes - yesterdayData.totalEpisodes;
            result.changePercent = (diff / yesterdayData.totalEpisodes) * 100f;
            result.improved = diff < 0;
        }

        return result;
    }

    /**
     * Helper to verify date string sequence ("yyyy-MM-dd").
     */
    private boolean isConsecutiveYesterday(String todayStr, String yesterdayStr) {
        if (todayStr == null || yesterdayStr == null) return false;

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        try {
            Date todayDate = sdf.parse(todayStr);
            Date yesterdayDate = sdf.parse(yesterdayStr);

            if (todayDate == null || yesterdayDate == null) return false;

            Calendar cal = Calendar.getInstance();
            cal.setTime(todayDate);
            cal.add(Calendar.DAY_OF_YEAR, -1);

            return sdf.format(cal.getTime()).equals(yesterdayStr);
        } catch (ParseException e) {
            return false;
        }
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