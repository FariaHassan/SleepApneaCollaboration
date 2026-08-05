package com.example.sleepapnea2;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Represents one detected snoring episode stored in Room.
 * startTimeMs and endTimeMs are offsets from midnight (00:00:00) in milliseconds.
 */
@Entity(tableName = "snoring_episodes")
public class SnoringEpisode {

    @PrimaryKey(autoGenerate = true)
    public long id;

    /** Date string "yyyy-MM-dd" this episode belongs to */
    public String date;

    /** Offset in ms from start of recording when snoring began */
    public long startTimeMs;

    /** Offset in ms from start of recording when snoring ended */
    public long endTimeMs;

    /** Duration in seconds */
    public float durationSec;

    /** Model confidence 0.0 – 1.0 */
    public float confidence;

    /**
     * Intensity derived from confidence:
     *   confidence >= 0.80 → "High"
     *   confidence >= 0.55 → "Medium"
     *   else               → "Low"
     */
    public String intensity;

    /** Snoring intensity as a 0–100 percentage (= round(confidence * 100)). This is
     *  the value the timeline / player card should display to the user. */
    public int intensityPercent;

    /** Peak loudness (dBFS-style, from AudioProcessor's amplitude_to_db) during this episode */
    public float peakAmplitude;

    /** Average loudness (dBFS-style) during this episode */
    public float avgAmplitude;

    /** Absolute path to the saved audio clip for this episode */
    public String audioFilePath;

    /** Recording session id — groups episodes from one night */
    public String sessionId;

    // ── helpers ────────────────────────────────────────────────

    public long getDurationMs() {
        return endTimeMs - startTimeMs;
    }

    public static String intensityFromConfidence(float confidence) {
        if (confidence >= 0.80f) return "High";
        if (confidence >= 0.55f) return "Medium";
        return "Low";
    }

    public static int percentFromConfidence(float confidence) {
        int pct = Math.round(confidence * 100f);
        if (pct < 0) return 0;
        if (pct > 100) return 100;
        return pct;
    }
}
