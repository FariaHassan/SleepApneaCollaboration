package com.example.sleepapnea2;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

@Dao
public interface HistoryDao {

    @Insert
    void insertRecord(HistoryRecord record);

    @Update
    void updateRecord(HistoryRecord record);

    @Delete
    void deleteRecord(HistoryRecord record);

    @Query("SELECT * FROM history_table ORDER BY id DESC")
    List<HistoryRecord> getAllRecords();
}