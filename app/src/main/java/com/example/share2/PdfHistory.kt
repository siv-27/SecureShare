package com.example.share2

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity
data class PdfHistory(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val fileName: String,
    val action: String, // LOCK or UNLOCK
    val timestamp: Long
)
