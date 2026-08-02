package com.example.sleepapnea2;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.*;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.*;

public class SnoringViewModel extends AndroidViewModel {

    private final SnoringRepository repository;
    private final String today = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());

    public final LiveData<List<SnoringEpisode>> todayEpisodes;
    public final LiveData<DailySummary> todaySummary;
    public final LiveData<List<DailySummary>> last7Days;

    private final MutableLiveData<AnalysisState> analysisState = new MutableLiveData<>();

    public SnoringViewModel(@NonNull Application application) {
        super(application);
        repository = new SnoringRepository(application);
        todayEpisodes = repository.getEpisodesForDate(today);
        todaySummary = repository.getSummaryForDate(today);
        last7Days = repository.getLast7Days();
    }

    public void analyseRecording(String wavPath, long recordingStartMs, float sleepDurationSec) {
        analysisState.setValue(AnalysisState.LOADING);
        repository.analyseRecording(wavPath, recordingStartMs, today, sleepDurationSec,
                new SnoringRepository.AnalysisCallback() {
                    @Override public void onComplete(int count) { analysisState.postValue(AnalysisState.SUCCESS); }
                    @Override public void onError(String message) { analysisState.postValue(AnalysisState.ERROR); }
                });
    }

    /**
     * Builds comparison dynamically based on the 2 most recent dates found in data.
     */
    public List<DailySummary> getPadded7Days(List<DailySummary> dbData) {
        List<DailySummary> paddedList = new ArrayList<>();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        Calendar cal = Calendar.getInstance();

        // Loop backwards from today (i=0 is today, i=6 is 6 days ago)
        for (int i = 6; i >= 0; i--) {
            cal.setTime(new Date());
            cal.add(Calendar.DAY_OF_YEAR, -i);
            String dateKey = sdf.format(cal.getTime());

            // Check if we have data for this date
            DailySummary found = null;
            if (dbData != null) {
                for (DailySummary s : dbData) {
                    if (s.date.equals(dateKey)) {
                        found = s;
                        break;
                    }
                }
            }

            // If found, add it; otherwise, add a "0" entry
            if (found != null) {
                paddedList.add(found);
            } else {
                DailySummary empty = new DailySummary();
                empty.date = dateKey;
                empty.totalEpisodes = 0;
                paddedList.add(empty);
            }
        }
        return paddedList;
    }
    /**
     * Builds comparison dynamically by sorting the last 7 days
     * and picking the 2 most recent records.
     */
// Inside SnoringViewModel.java

    public ComparisonResult buildComparison(List<DailySummary> summaries) {
        if (summaries == null || summaries.isEmpty()) return null;

        // 1. Sort summaries by date descending (Newest first)
        summaries.sort((a, b) -> b.date.compareTo(a.date));

        ComparisonResult cmp = new ComparisonResult();
        SimpleDateFormat dayFormat = new SimpleDateFormat("EEE", Locale.getDefault());

        // 2. The first item is always the "Latest"
        DailySummary latest = summaries.get(0);
        cmp.todayDateStr = dayFormat.format(parseDate(latest.date));
        cmp.todayHigh = latest.highEpisodes;
        cmp.todayMedium = latest.mediumEpisodes;

        // 3. The second item is the "Previous"
        if (summaries.size() > 1) {
            DailySummary previous = summaries.get(1);
            cmp.yesterdayDateStr = dayFormat.format(parseDate(previous.date));
            cmp.yesterdayHigh = previous.highEpisodes;
            cmp.yesterdayMedium = previous.mediumEpisodes;
        } else {
            // No second day data available
            cmp.yesterdayDateStr = "N/A";
            cmp.yesterdayHigh = 0;
            cmp.yesterdayMedium = 0;
        }
        return cmp;
    }

    // Inner class
    public static class ComparisonResult {
        public String todayDateStr;
        public String yesterdayDateStr;
        public int todayHigh, todayMedium;
        public int yesterdayHigh, yesterdayMedium;
    }
    private boolean isConsecutiveYesterday(String todayStr, String yesterdayStr) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        try {
            Date todayDate = sdf.parse(todayStr);
            Date yesterdayDate = sdf.parse(yesterdayStr);
            if (todayDate == null || yesterdayDate == null) return false;

            Calendar cal = Calendar.getInstance();
            cal.setTime(todayDate);
            cal.add(Calendar.DAY_OF_YEAR, -1);

            return sdf.format(cal.getTime()).equals(yesterdayStr);
        } catch (ParseException e) { return false; }
    }

    // ── Inner classes ────────────────────────────────────────────

    public enum AnalysisState { LOADING, SUCCESS, ERROR }


    private Date parseDate(String dateStr) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            return sdf.parse(dateStr);
        } catch (Exception e) {
            return new Date(); // Returns today's date if parsing fails
        }
    }
}