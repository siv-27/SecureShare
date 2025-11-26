package com.example.share2

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface PdfHistoryDao {
    @Insert
    suspend fun insert(history: PdfHistory)

    @Query("SELECT * FROM PdfHistory ORDER BY timestamp DESC")
    suspend fun getAll(): List<PdfHistory>
}
