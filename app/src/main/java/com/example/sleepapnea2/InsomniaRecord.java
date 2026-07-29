package com.example.sleepapnea2;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Room entity for one saved insomnia entry (ONE DAY).
 *
 * The model works on 7-day averages, so each day the user logs is stored as a
 * row here and insomnia_result averages the most recent seven.
 *
 * CHANGED: `age` was removed (it is not a model feature any more) and
 * `daytimeDysfunction` was added ("Yes" / "No" — DSM-5 criterion B: fatigue,
 * sleepiness, poor concentration, mood disturbance, or impaired work/social
 * functioning during the day).
 *
 * NOTE: this is a schema change. Bump the version number in AppDatabase and
 * either add a Migration or call .fallbackToDestructiveMigration() on the
 * builder, otherwise the app will crash on first launch for existing users.
 */
@Entity(tableName = "insomnia_table")
public class InsomniaRecord {

    @PrimaryKey(autoGenerate = true)
    private int id;

    private String date;                // real-time date & time
    private String sleepDuration;       // e.g. "7h 30m"
    private String quality;             // e.g. "7"
    private String stress;              // e.g. "Anxious · 5/10"
    private String bmi;
    private String caffeine;            // mg
    private String screenTime;          // minutes
    private String workHours;
    private String daytimeDysfunction;  // "Yes" / "No"
    private String condition;           // mental health condition
    private String insomniaScore;       // model probability as percent, e.g. "42.5"

    public InsomniaRecord(String date, String sleepDuration, String quality,
                          String stress, String bmi, String caffeine, String screenTime,
                          String workHours, String daytimeDysfunction, String condition,
                          String insomniaScore) {
        this.date = date;
        this.sleepDuration = sleepDuration;
        this.quality = quality;
        this.stress = stress;
        this.bmi = bmi;
        this.caffeine = caffeine;
        this.screenTime = screenTime;
        this.workHours = workHours;
        this.daytimeDysfunction = daytimeDysfunction;
        this.condition = condition;
        this.insomniaScore = insomniaScore;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public String getSleepDuration() { return sleepDuration; }
    public void setSleepDuration(String sleepDuration) { this.sleepDuration = sleepDuration; }

    public String getQuality() { return quality; }
    public void setQuality(String quality) { this.quality = quality; }

    public String getStress() { return stress; }
    public void setStress(String stress) { this.stress = stress; }

    public String getBmi() { return bmi; }
    public void setBmi(String bmi) { this.bmi = bmi; }

    public String getCaffeine() { return caffeine; }
    public void setCaffeine(String caffeine) { this.caffeine = caffeine; }

    public String getScreenTime() { return screenTime; }
    public void setScreenTime(String screenTime) { this.screenTime = screenTime; }

    public String getWorkHours() { return workHours; }
    public void setWorkHours(String workHours) { this.workHours = workHours; }

    public String getDaytimeDysfunction() { return daytimeDysfunction; }
    public void setDaytimeDysfunction(String daytimeDysfunction) { this.daytimeDysfunction = daytimeDysfunction; }

    public String getCondition() { return condition; }
    public void setCondition(String condition) { this.condition = condition; }

    public String getInsomniaScore() { return insomniaScore; }
    public void setInsomniaScore(String insomniaScore) { this.insomniaScore = insomniaScore; }
}