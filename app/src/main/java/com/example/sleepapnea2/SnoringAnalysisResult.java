package com.example.sleepapnea2;

import java.util.List;

public class SnoringAnalysisResult {
    public Summary summary;
    public List<Episode> episodes;

    public static class Summary {
        public float total_duration_sec;
        public int num_episodes;
        public float snoring_frequency_per_hour;
        public float avg_intensity_db;
    }

    public static class Episode {
        public float start_sec;
        public float end_sec;
        public float duration_sec;
        public float peak_intensity_db;

        // Add this line so your Processor can store the clip path
        public String audio_file_path;
    }
}