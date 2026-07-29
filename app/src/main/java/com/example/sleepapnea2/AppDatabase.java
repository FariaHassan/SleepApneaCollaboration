package com.example.sleepapnea2;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

// version 1 -> 2: added InsomniaRecord table.
// version 2 -> 3: added insomniaScore column to InsomniaRecord.
// version 3 -> 4: InsomniaRecord dropped `age` and added `daytimeDysfunction`
//                 (the 7-day model has no age feature, and DSM-5 criterion B
//                 needs the daytime-impact flag).
//
// IMPORTANT: fallbackToDestructiveMigration() only fires when this version
// number CHANGES. Editing an @Entity without bumping it throws
// "Room cannot verify the data integrity ... Expected identity hash ...".
// Rule of thumb: touch an entity class, add one to the version.
@Database(entities = {HistoryRecord.class, InsomniaRecord.class}, version = 4, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {

    private static AppDatabase instance;

    public abstract HistoryDao historyDao();
    public abstract InsomniaDao insomniaDao();

    public static synchronized AppDatabase getInstance(Context context) {
        if (instance == null) {
            instance = Room.databaseBuilder(context.getApplicationContext(),
                            AppDatabase.class, "sleep_apnea_db")
                    .fallbackToDestructiveMigration()
                    .allowMainThreadQueries() // মেইন থ্রেডে ডেটাবেস অপারেশনের জন্য
                    .build();
        }
        return instance;
    }
}