package com.example.sleepapnea2;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

// version bumped 1 -> 2: SnoringEpisode.intensityPercent and DailySummary.riskScore were
// added. fallbackToDestructiveMigration() below means upgrading wipes existing local rows
// instead of crashing on the old schema -- fine for this app's local-only cache data, but
// call it out to the user before shipping if that data matters to them.
@Database(
    entities = { SnoringEpisode.class, DailySummary.class },
    version  = 2,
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
