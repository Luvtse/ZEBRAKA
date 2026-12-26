package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_dreams")
data class DreamHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val originalDreamText: String,
    val sceneTitle: String,
    val sceneDescription: String,
    val mood: String,
    val choicesMadeJson: String,
    val timestamp: Long = System.currentTimeMillis(),
    val cloudStoryId: String? = null,
    val userId: String? = null,
    val inputLanguage: String = "en",
    val outputLanguage: String = "en",
    val syncStatus: String = "local_only",
)
