package com.yc.navigator.ui.components

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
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
                sortByPosition = true
            }.getText(document)
        }
    }
}

fun findPdfTextMatches(pageTexts: List<String>, query: String): List<PdfTextMatch> {
    val target = query.trim().lowercase(Locale.ROOT).filterNot(Char::isWhitespace)
    if (target.isEmpty()) return emptyList()

    val matches = mutableListOf<PdfTextMatch>()
    pageTexts.forEachIndexed { pageIndex, text ->
        val source = text.lowercase(Locale.ROOT).filterNot(Char::isWhitespace)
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


data class PdfTextHighlight(
    val pageIndex: Int,
    val matchIndex: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

private data class PositionedPdfChar(
    val value: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/**
 * Extracts character bounds for every occurrence so the PDF viewer can paint
 * visible highlights over the rendered page bitmap.
 */
fun extractPdfTextHighlights(
    context: Context,
    file: File,
    query: String
): List<PdfTextHighlight> {
    val target = query.trim().lowercase(Locale.ROOT).filterNot(Char::isWhitespace)
    if (target.isEmpty()) return emptyList()

    PDFBoxResourceLoader.init(context.applicationContext)
    PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { document ->
        val highlights = mutableListOf<PdfTextHighlight>()
        var globalMatchIndex = 0

        for (pageIndex in 0 until document.numberOfPages) {
            val page = document.getPage(pageIndex)
            val cropBox = page.cropBox
            val rotation = ((page.rotation % 360) + 360) % 360
            val pageWidth = if (rotation == 90 || rotation == 270) cropBox.height else cropBox.width
            val pageHeight = if (rotation == 90 || rotation == 270) cropBox.width else cropBox.height
            if (pageWidth <= 0f || pageHeight <= 0f) continue

            val positions = mutableListOf<TextPosition>()
            val stripper = object : PDFTextStripper() {
                override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
                    positions.addAll(textPositions)
                }
            }.apply {
                startPage = pageIndex + 1
                endPage = pageIndex + 1
                sortByPosition = true
            }
            stripper.getText(document)

            val chars = positions.flatMap { position ->
                val unicode = position.unicode ?: ""
                if (unicode.isEmpty()) emptyList()
                else {
                    val left = (position.xDirAdj / pageWidth).coerceIn(0f, 1f)
                    val top = ((position.yDirAdj - position.heightDir) / pageHeight).coerceIn(0f, 1f)
                    val right = ((position.xDirAdj + position.widthDirAdj) / pageWidth).coerceIn(0f, 1f)
                    val bottom = (position.yDirAdj / pageHeight).coerceIn(0f, 1f)
                    unicode.flatMap { char ->
                        char.toString().lowercase(Locale.ROOT)
                            .filterNot(Char::isWhitespace)
                            .map { normalizedChar ->
                                PositionedPdfChar(
                                    normalizedChar.toString(),
                                    left,
                                    top,
                                    right.coerceAtLeast(left),
                                    bottom.coerceAtLeast(top)
                                )
                            }
                    }
                }
            }
            val source = chars.joinToString("") { it.value }
            var searchFrom = 0
            while (searchFrom <= source.length - target.length) {
                val foundAt = source.indexOf(target, searchFrom)
                if (foundAt < 0) break
                val matchChars = chars.subList(foundAt, (foundAt + target.length).coerceAtMost(chars.size))
                matchChars.forEach { char ->
                    highlights += PdfTextHighlight(
                        pageIndex = pageIndex,
                        matchIndex = globalMatchIndex,
                        left = char.left,
                        top = char.top,
                        right = char.right,
                        bottom = char.bottom
                    )
                }
                globalMatchIndex++
                searchFrom = foundAt + target.length
            }
        }
        return highlights
    }
}
