package com.readingspace.app.data

import kotlinx.serialization.Serializable

@Serializable
data class Series(
    val id: String,
    val sourceId: String,
    val externalId: String,
    val title: String,
    val author: String,
    val coverUrl: String,
    val synopsis: String = "",
    val status: String = "ongoing",
    val mediaType: String = "manga",
    val collections: List<String> = listOf("Reading"),
    val favorite: Boolean = false
)

@Serializable
data class LibraryData(
    val series: List<Series> = emptyList(),
    val collections: List<String> = listOf("Reading", "Completed", "Plan to Read"),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class SourceSeries(
    val externalId: String,
    val sourceId: String,
    val title: String,
    val author: String,
    val coverUrl: String,
    val mediaType: String
)

@Serializable
data class SourceChapter(
    val id: String,
    val number: String,
    val title: String,
    val scanlator: String
)

@Serializable
data class ChapterContent(
    val mediaType: String,
    val pages: List<String> = emptyList(),
    val htmlContent: String? = null
)
