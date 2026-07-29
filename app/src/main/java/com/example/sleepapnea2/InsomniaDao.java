package com.example.sleepapnea2;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

@Dao
public interface InsomniaDao {

    @Insert
    void insertRecord(InsomniaRecord record);

    @Update
    void updateRecord(InsomniaRecord record);

    @Delete
    void deleteRecord(InsomniaRecord record);

    @Query("SELECT * FROM insomnia_table ORDER BY id DESC")
    List<InsomniaRecord> getAllRecords();

    /**
     * The most recent N entries, newest first. insomnia_result calls this with
     * 7 to build the averages the model expects.
     */
    @Query("SELECT * FROM insomnia_table ORDER BY id DESC LIMIT :limit")
    List<InsomniaRecord> getRecentRecords(int limit);

    @Query("SELECT COUNT(*) FROM insomnia_table")
    int countRecords();
}