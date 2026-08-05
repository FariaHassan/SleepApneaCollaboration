package com.example.sleepapnea2;

import android.app.Application;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * This class was referenced throughout SnoringActivity (todayEpisodes, todaySummary,
 * last7Days, analyseRecording(), buildComparison(), getPadded7Days(), ComparisonResult)
 * but didn't exist in the uploaded project -- the app could not have compiled without it.
 * Recreated here to match how SnoringActivity uses it.
 */
public class SnoringViewModel extends AndroidViewModel {

    private static final String TAG = "SnoringViewModel";
    private static final SimpleDateFormat DATE_FORMAT =
            new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());

    private final SnoringRepository repository;
    private final String todayDate;

    public final LiveData<List<SnoringEpisode>> todayEpisodes;
    public final LiveData<DailySummary> todaySummary;
    public final LiveData<List<DailySummary>> last7Days;

    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();

    public SnoringViewModel(@NonNull Application application) {
        super(application);
        repository = new SnoringRepository(application);
        todayDate = DATE_FORMAT.format(new Date());

        // Top-3-by-intensity query, not "latest 3" -- this is what the timeline card needs.
        todayEpisodes = repository.getTopEpisodesForDate(todayDate);
        todaySummary = repository.getSummaryForDate(todayDate);
        last7Days = repository.getLast7Days();
    }

    /** Kicks off the batch analysis of a just-finished recording. Derives the "date"
     *  bucket from the recording's own start time (not "now"), so a session that
     *  started at 11:45pm and is analysed the next morning is still filed under the
     *  night it happened. */
    public void analyseRecording(String wavPath, long recordingStartMs, float sleepDurationSec) {
        String date = DATE_FORMAT.format(new Date(recordingStartMs));
        repository.analyseRecording(wavPath, recordingStartMs, date, sleepDurationSec,
                new SnoringRepository.AnalysisCallback() {
                    @Override
                    public void onComplete(int episodeCount) {
                        Log.d(TAG, "Analysis complete: " + episodeCount + " episodes.");
                        // Room's LiveData queries above pick this up automatically --
                        // no manual refresh call needed.
                    }

                    @Override
                    public void onError(String message) {
                        Log.e(TAG, "Analysis failed: " + message);
                        errorMessage.postValue(message);
                    }
                });
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    /** Pads/reverses the DAO's "last 7, newest first" result into exactly 7 entries,
     *  oldest -> newest (left -> right on the bar chart), filling any missing day with
     *  an empty DailySummary so the chart always shows a full week. */
    public List<DailySummary> getPadded7Days(List<DailySummary> fromDb) {
        java.util.Map<String, DailySummary> byDate = new java.util.HashMap<>();
        if (fromDb != null) {
            for (DailySummary s : fromDb) byDate.put(s.date, s);
        }

        List<DailySummary> padded = new ArrayList<>();
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DATE, -6);
        for (int i = 0; i < 7; i++) {
            String dateStr = DATE_FORMAT.format(cal.getTime());
            DailySummary s = byDate.get(dateStr);
            if (s == null) {
                s = new DailySummary();
                s.date = dateStr;
            }
            padded.add(s);
            cal.add(Calendar.DATE, 1);
        }
        return padded;
    }

    /** Builds the "today vs yesterday" high/medium episode comparison shown in the
     *  insight card. */
    public ComparisonResult buildComparison(List<DailySummary> fromDb) {
        java.util.Map<String, DailySummary> byDate = new java.util.HashMap<>();
        if (fromDb != null) {
            for (DailySummary s : fromDb) byDate.put(s.date, s);
        }

        Calendar cal = Calendar.getInstance();
        String todayStr = DATE_FORMAT.format(cal.getTime());
        cal.add(Calendar.DATE, -1);
        String yesterdayStr = DATE_FORMAT.format(cal.getTime());

        DailySummary today = byDate.get(todayStr);
        DailySummary yesterday = byDate.get(yesterdayStr);

        ComparisonResult result = new ComparisonResult();
        result.todayDateStr = todayStr;
        result.yesterdayDateStr = (yesterday != null) ? yesterdayStr : "N/A";
        result.todayHigh = today != null ? today.highEpisodes : 0;
        result.todayMedium = today != null ? today.mediumEpisodes : 0;
        result.yesterdayHigh = yesterday != null ? yesterday.highEpisodes : 0;
        result.yesterdayMedium = yesterday != null ? yesterday.mediumEpisodes : 0;
        return result;
    }

    public static class ComparisonResult {
        public String todayDateStr;
        public String yesterdayDateStr;
        public int todayHigh;
        public int todayMedium;
        public int yesterdayHigh;
        public int yesterdayMedium;
    }
}
