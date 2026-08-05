package com.example.sleepapnea2;

import androidx.lifecycle.LiveData;
import androidx.room.*;

import java.util.List;

@Dao
public interface SnoringEpisodeDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<SnoringEpisode> episodes);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insert(SnoringEpisode episode);

    @Query("SELECT * FROM snoring_episodes WHERE date = :date ORDER BY startTimeMs ASC")
    LiveData<List<SnoringEpisode>> getEpisodesForDate(String date);

    @Query("SELECT * FROM snoring_episodes WHERE date = :date ORDER BY startTimeMs ASC")
    List<SnoringEpisode> getEpisodesForDateSync(String date);

    @Query("SELECT * FROM snoring_episodes WHERE sessionId = :sessionId ORDER BY startTimeMs ASC")
    List<SnoringEpisode> getEpisodesForSession(String sessionId);

    @Query("SELECT COUNT(*) FROM snoring_episodes WHERE date = :date")
    int countForDate(String date);

    @Query("SELECT * FROM snoring_episodes WHERE date = :date ORDER BY durationSec DESC LIMIT 1")
    SnoringEpisode getLongestForDate(String date);

    @Query("SELECT * FROM snoring_episodes WHERE date = :date ORDER BY durationSec ASC LIMIT 1")
    SnoringEpisode getShortestForDate(String date);

    @Query("SELECT * FROM snoring_episodes WHERE date = :date ORDER BY confidence DESC LIMIT 1")
    SnoringEpisode getHighestIntensityForDate(String date);

    /** The timeline card: top 3 episodes by intensity/confidence for a date, highest first.
     *  LiveData so the RecyclerView updates itself the instant a batch analysis finishes
     *  inserting rows — no manual refresh needed. */
    @Query("SELECT * FROM snoring_episodes WHERE date = :date ORDER BY confidence DESC LIMIT 3")
    LiveData<List<SnoringEpisode>> getTopEpisodesForDate(String date);

    @Query("SELECT * FROM snoring_episodes WHERE date = :date ORDER BY confidence DESC LIMIT 3")
    List<SnoringEpisode> getTopEpisodesForDateSync(String date);

    @Query("DELETE FROM snoring_episodes WHERE date = :date")
    void deleteForDate(String date);
}
