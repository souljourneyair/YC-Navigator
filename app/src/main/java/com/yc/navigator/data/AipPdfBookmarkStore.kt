package com.yc.navigator.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class AipPdfBookmark(
    val id: String,
    val pdfUrl: String,
    val pdfTitle: String,
    val pageIndex: Int,
    val title: String
)

class AipPdfBookmarkStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): List<AipPdfBookmark> = runCatching {
        json.decodeFromString<List<AipPdfBookmark>>(
            preferences.getString(KEY_BOOKMARKS, "[]") ?: "[]"
        ).filter { it.pdfUrl.isNotBlank() && it.pageIndex >= 0 }
    }.getOrDefault(emptyList())

    fun save(bookmarks: List<AipPdfBookmark>) {
        preferences.edit()
            .putString(KEY_BOOKMARKS, json.encodeToString(bookmarks))
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "aip_pdf_bookmarks"
        const val KEY_BOOKMARKS = "items"
    }
}
