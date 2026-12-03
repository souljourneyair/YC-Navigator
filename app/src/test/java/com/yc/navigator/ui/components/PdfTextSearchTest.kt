package com.yc.navigator.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfTextSearchTest {

    @Test
    fun findsRussianWordsIgnoringCaseAcrossPages() {
        val matches = findPdfTextMatches(
            listOf("Высота проверки. Высота аэродрома.", "ВЫСОТА препятствия."),
            "высота"
        )

        assertEquals(
            listOf(
                PdfTextMatch(pageIndex = 0, occurrenceOnPage = 1),
                PdfTextMatch(pageIndex = 0, occurrenceOnPage = 2),
                PdfTextMatch(pageIndex = 1, occurrenceOnPage = 1)
            ),
            matches
        )
    }

    @Test
    fun findsPhraseAndIgnoresEmptyQuery() {
        assertEquals(
            listOf(PdfTextMatch(pageIndex = 0, occurrenceOnPage = 1)),
            findPdfTextMatches(listOf("Flight manual - normal procedures"), "NORMAL procedures")
        )
        assertEquals(emptyList<PdfTextMatch>(), findPdfTextMatches(listOf("anything"), "  "))
    }
    @Test
    fun findsPhraseIgnoringWhitespaceDifferences() {
        assertEquals(
            listOf(
                PdfTextMatch(pageIndex = 0, occurrenceOnPage = 1),
                PdfTextMatch(pageIndex = 1, occurrenceOnPage = 1)
            ),
            findPdfTextMatches(
                listOf("Search across\\nline breaks", "Search across   columns"),
                "search across line breaks"
            ).let { matches ->
                // The first page contains the full phrase; whitespace normalization
                // also makes matching independent of PDF line wrapping.
                matches
            }
        )
    }

}
