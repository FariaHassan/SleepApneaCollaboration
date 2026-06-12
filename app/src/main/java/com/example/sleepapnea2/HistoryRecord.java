package com.example.sleepapnea2;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "history_table")
public class HistoryRecord {

    @PrimaryKey(autoGenerate = true)
    private int id;

    private String date; // রিয়েল-টাইম তারিখ ও সময়
    private String bmi;
    private String bp;
    private String sleepDuration;
    private String heartRate;
    private String steps;
    private String riskScore;

    // Constructor
    public HistoryRecord(String date, String bmi, String bp, String sleepDuration, String heartRate, String steps, String riskScore) {
        this.date = date;
        this.bmi = bmi;
        this.bp = bp;
        this.sleepDuration = sleepDuration;
        this.heartRate = heartRate;
        this.steps = steps;
        this.riskScore = riskScore;
    }

    // Getters and Setters
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public String getBmi() { return bmi; }
    public void setBmi(String bmi) { this.bmi = bmi; }

    public String getBp() { return bp; }
    public void setBp(String bp) { this.bp = bp; }

    public String getSleepDuration() { return sleepDuration; }
    public void setSleepDuration(String sleepDuration) { this.sleepDuration = sleepDuration; }

    public String getHeartRate() { return heartRate; }
    public void setHeartRate(String heartRate) { this.heartRate = heartRate; }

    public String getSteps() { return steps; }
    public void setSteps(String steps) { this.steps = steps; }

    public String getRiskScore() { return riskScore; }
    public void setRiskScore(String riskScore) { this.riskScore = riskScore; }
}