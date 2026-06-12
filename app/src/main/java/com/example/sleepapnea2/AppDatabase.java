package com.example.sleepapnea2;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

@Database(entities = {HistoryRecord.class}, version = 1, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {

    private static AppDatabase instance;
    public abstract HistoryDao historyDao();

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