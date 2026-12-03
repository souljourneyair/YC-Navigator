package com.yc.navigator.ui.components

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.util.Locale

data class PdfTextMatch(
    val pageIndex: Int,
    val occurrenceOnPage: Int
)

fun extractPdfPageTexts(context: Context, file: File): List<String> {
    PDFBoxResourceLoader.init(context.applicationContext)
    PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { document ->
        return (0 until document.numberOfPages).map { pageIndex ->
            PDFTextStripper().apply {
                startPage = pageIndex + 1
                endPage = pageIndex + 1
            }.getText(document)
        }
    }
}

fun findPdfTextMatches(pageTexts: List<String>, query: String): List<PdfTextMatch> {
    val target = query.trim().lowercase(Locale.ROOT)
    if (target.isEmpty()) return emptyList()

    val matches = mutableListOf<PdfTextMatch>()
    pageTexts.forEachIndexed { pageIndex, text ->
        val source = text.lowercase(Locale.ROOT)
        var fromIndex = 0
        var occurrence = 0
        while (fromIndex <= source.length - target.length) {
            val foundAt = source.indexOf(target, fromIndex)
            if (foundAt < 0) break
            occurrence += 1
            matches += PdfTextMatch(pageIndex, occurrence)
            fromIndex = foundAt + target.length
        }
    }
    return matches
}
