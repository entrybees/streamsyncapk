package com.example.livetv.data

data class LiveCategory(val id: String, val name: String)

data class LiveChannel(
    val id: String,
    val name: String,
    val iconUrl: String?,
    val categoryId: String?,
    val hasArchive: Boolean,
    val archiveDurationDays: Int
)
