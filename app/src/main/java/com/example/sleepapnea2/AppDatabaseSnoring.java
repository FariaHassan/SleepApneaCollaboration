package com.example.sleepapnea2;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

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

    static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            // Example SQL command to alter your table schema safely
            database.execSQL("ALTER TABLE snoring_table ADD COLUMN new_column_name INTEGER NOT NULL DEFAULT 0");
        }
    };


}
