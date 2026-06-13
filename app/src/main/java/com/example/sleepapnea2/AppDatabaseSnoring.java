package com.example.sleepapnea2;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

@Database(
    entities = { SnoringEpisode.class, DailySummary.class },
    version  = 1,
    exportSchema = false
)
public abstract class AppDatabaseSnoring extends RoomDatabase {

    private static volatile AppDatabaseSnoring INSTANCE;

    public abstract SnoringEpisodeDao episodeDao();
    public abstract DailySummaryDao   summaryDao();

    public static AppDatabaseSnoring getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabaseSnoring.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                            context.getApplicationContext(),
                            AppDatabaseSnoring.class,
                            "snoring_db"
                    ).fallbackToDestructiveMigration().build();
                }
            }
        }
        return INSTANCE;
    }
}
