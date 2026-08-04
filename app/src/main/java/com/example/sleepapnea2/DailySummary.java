package com.example.sleepapnea2;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Daily aggregated snoring summary — one row per date.
 * Computed after each recording session and stored for the 7-day chart.
 */
@Entity(tableName = "daily_summaries")
public class DailySummary {

    @PrimaryKey
    @NonNull
    public String date = ""; // "yyyy-MM-dd"

    public int totalEpisodes;
    public int highEpisodes;
    public int mediumEpisodes;
    public int lowEpisodes;

    /** Snoring episodes per hour of recording. */
    public float frequencyPerHour;

    /** Total snoring duration in seconds */
    public float totalSnoringDurationSec;

    /** Total sleep duration in seconds (from recording length) */
    public float totalSleepDurationSec;

    public float avgEpisodeDurationSec;

    public float highestConfidence;
    public float lowestConfidence;

    /** Path to the longest snoring audio clip */
    public String longestEpisodePath;
    public float  longestEpisodeSec;

    /** Path to the shortest snoring audio clip */
    public String shortestEpisodePath;
    public float  shortestEpisodeSec;
}
