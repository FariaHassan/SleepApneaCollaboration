package com.example.sleepapnea2;

import androidx.lifecycle.LiveData;
import androidx.room.*;

import java.util.List;

@Dao
public interface DailySummaryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(DailySummary summary);

    @Query("SELECT * FROM daily_summaries WHERE date = :date LIMIT 1")
    LiveData<DailySummary> getSummaryForDate(String date);

    @Query("SELECT * FROM daily_summaries WHERE date = :date LIMIT 1")
    DailySummary getSummaryForDateSync(String date);

    /** Last 7 days, newest first. SnoringViewModel#getPadded7Days() reverses this
     *  (and fills gaps) into oldest→newest order for the bar chart. */
    @Query("SELECT * FROM daily_summaries ORDER BY date DESC LIMIT 7")
    LiveData<List<DailySummary>> getLast7Days();

    @Query("SELECT * FROM daily_summaries ORDER BY date DESC LIMIT 7")
    List<DailySummary> getLast7DaysSync();
}
