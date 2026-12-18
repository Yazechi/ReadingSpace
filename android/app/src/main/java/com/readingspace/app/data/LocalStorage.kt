package com.readingspace.app.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class LocalStorage(context: Context) {
    private val dir = File(context.filesDir, "readingspace").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun loadLibrary(): LibraryData {
        val file = File(dir, "library.json")
        return if (file.exists()) {
            runCatching { json.decodeFromString<LibraryData>(file.readText()) }.getOrDefault(LibraryData())
        } else {
            LibraryData()
        }
    }

    fun saveLibrary(data: LibraryData) {
        File(dir, "library.json").writeText(json.encodeToString(data))
    }
}
