package com.yc.navigator.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AipSitemapParserTest {
    @Test
    fun parsesNestedSitemapItems() {
        val html = """
            <ul>
              <li><a href="/products/?lang=en">Products</a>
                <ul>
                  <li><a href="/rnkcdr/?lang=en">RNK Chart Collections</a></li>
                </ul>
              </li>
            </ul>
        """.trimIndent()

        val result = AipMenuRepository.parseSitemap(html)

        assertEquals(1, result.size)
        assertEquals("Products", result[0].title)
        assertEquals("https://aip.caica.ru/products/?lang=en", result[0].url)
        assertEquals(1, result[0].children.size)
        assertEquals("RNK Chart Collections", result[0].children[0].title)
        assertEquals("https://aip.caica.ru/rnkcdr/?lang=en", result[0].children[0].url)
    }

    @Test
    fun ignoresExternalAndNonHttpsLinks() {
        val html = """
            <ul>
              <li><a href="https://example.com/outside">External</a></li>
              <li><a href="http://aip.caica.ru/insecure">Insecure</a></li>
              <li><a href="javascript:void(0)">Script</a></li>
              <li><a href="/public/?lang=en">Public</a></li>
            </ul>
        """.trimIndent()

        val result = AipMenuRepository.parseSitemap(html)

        assertEquals(1, result.size)
        assertEquals("Public", result[0].title)
    }

    @Test
    fun preservesPdfQueryParameters() {
        val html = """<ul><li><a href="/files/current.pdf?download=1">Current PDF</a></li></ul>"""

        val result = AipMenuRepository.parseSitemap(html)

        assertTrue(result.single().url.endsWith("/files/current.pdf?download=1"))
    }

    @Test
    fun parsesRelativeLinksAgainstTheSecondarySitemapHost() {
        val html = """<ul><li><a href="/rnkcdr/?lang=en">Conditional Routes</a></li></ul>"""

        val result = AipMenuRepository.parseSitemap(
            html,
            "https://post.caica.ru/map_sait/?lang=en"
        )

        assertEquals("https://post.caica.ru/rnkcdr/?lang=en", result.single().url)
    }

    @Test
    fun allowsLegacyHttpFramesOnlyOnCaicaAndRejectsPersonalFolders() {
        assertTrue(isAllowedCaicaBrowserUrl(
            "http://www.caica.ru/ANI_Official/Aip/html/menu.htm"
        ))
        assertTrue(isAllowedCaicaBrowserUrl(
            "https://aip.caica.ru/ANI_Official/Aip/html/eng.htm"
        ))
        assertTrue(!isAllowedCaicaBrowserUrl(
            "http://example.com/ANI_Official/Aip/html/menu.htm"
        ))
        assertTrue(!isAllowedCaicaBrowserUrl(
            "http://www.caica.ru/person/123/"
        ))
        assertTrue(!isAllowedCaicaBrowserUrl("file:///etc/passwd"))
    }

    @Test
    fun parsesNavigationLinksExtractedFromTheLiveFrameset() {
        val json = """[
            {"title":"GEN 0","url":"https://www.caica.ru/ANI_Official/Aip/html/gen0.htm"},
            {"title":"ENR 1","url":"https://www.caica.ru/ANI_Official/Aip/html/enr1.htm"},
            {"title":"Personal folder","url":"https://www.caica.ru/person/123/"},
            {"title":"External","url":"https://example.com/aip.pdf"}
        ]"""
        val encoded = org.json.JSONObject().put("value", json).toString()
        val result = parseAipFrameLinksJson(encoded.substringAfter("\"value\":").dropLast(1))
        assertEquals(listOf("GEN 0", "ENR 1"), result.map { it.title })
        assertEquals(
            "https://www.caica.ru/ANI_Official/Aip/html/gen0.htm",
            result.first().url
        )
    }

    @Test
    fun parsesNestedNavigationTreeAndFiltersProtectedChildren() {
        val json = """[
            {
                "title":"ENR",
                "url":"https://www.caica.ru/ANI_Official/Aip/html/enr.htm",
                "children":[
                    {
                        "title":"ENR 1",
                        "url":"https://www.caica.ru/ANI_Official/Aip/html/enr1.htm",
                        "children":[
                            {
                                "title":"ENR 1.1",
                                "url":"https://www.caica.ru/ANI_Official/Aip/html/enr1_1.htm",
                                "children":[]
                            },
                            {
                                "title":"Personal folder",
                                "url":"https://www.caica.ru/person/123/",
                                "children":[]
                            }
                        ]
                    }
                ]
            }
        ]"""
        val encoded = org.json.JSONObject().put("value", json).toString()
        val result = parseAipFrameLinksJson(encoded.substringAfter("\"value\":").dropLast(1))

        assertEquals(1, result.size)
        assertEquals("ENR", result.single().title)
        assertEquals("ENR 1", result.single().children.single().title)
        assertEquals(
            "ENR 1.1",
            result.single().children.single().children.single().title
        )
        assertEquals(
            "https://www.caica.ru/ANI_Official/Aip/html/enr1_1.htm",
            result.single().children.single().children.single().url
        )
    }

    @Test
    fun menuStartsFromTheExactOfficialAipFramesetUrl() {
        val root = AipMenuRepository.load().single()
        assertEquals("AIP", root.title)
        assertEquals(
            "https://www.caica.ru/ANI_Official/Aip/html/eng.htm",
            root.url
        )
    }

    @Test
    fun extractsOnlyConfirmedPublicSupplementaryCatalogues() {
        val nodes = listOf(
            AipMenuNode("1", "CDR", "https://post.caica.ru/rnkcdr/?lang=en"),
            AipMenuNode("2", "Local airway chart bulletins", "https://post.caica.ru/dnlddb_map/?lang=en"),
            AipMenuNode("3", "Local airway RNK bulletins", "https://post.caica.ru/dnlddb_mvl/?lang=en"),
            AipMenuNode("4", "Database bulletins", "https://post.caica.ru/dnlddbch/?lang=en"),
            AipMenuNode("5", "RNK Series R bulletins", "https://post.caica.ru/dnlddb_r/?lang=en"),
            AipMenuNode("6", "Operational RNK updates", "https://post.caica.ru/OperRNC/?lang=en"),
            AipMenuNode("7", "Personal folders", "https://post.caica.ru/personal/?lang=en")
        )

        val result = AipMenuRepository.extractPublicSupplementaryResources(nodes)

        assertEquals(
            setOf("/rnkcdr/", "/dnlddb_map/", "/dnlddb_mvl/", "/dnlddbch/", "/dnlddb_r/", "/OperRNC/".lowercase()),
            result.map { java.net.URL(it.url).path.lowercase() }.toSet()
        )
    }

    @Test
    fun allowsOfficialAipButExcludesPersonalFolders() {
        val html = """
            <ul>
              <li><a href="/ANI_Official/Aip/?lang=en">Official AIP</a></li>
              <li><a href="/ANI_Official/dnldaip/?lang=en">AIRAC Amendments</a></li>
              <li><a href="/person/?lang=en">Personal Folders</a></li>
              <li><a href="/personal/?lang=en">Personal Documents</a></li>
              <li><a href="/public/notice/?lang=en">Public Notice</a></li>
            </ul>
        """.trimIndent()

        val result = AipMenuRepository.parseSitemap(html)

        assertEquals(3, result.size)
        assertEquals("Official AIP", result[0].title)
        assertEquals("AIRAC Amendments", result[1].title)
        assertEquals("Public Notice", result[2].title)
        assertTrue(!isProtectedCaicaUrl("https://www.caica.ru/ANI_Official/Aip/html/eng.htm"))
        assertTrue(isProtectedCaicaUrl("https://post.caica.ru/person/?lang=en"))
        assertTrue(isProtectedCaicaUrl("https://post.caica.ru/personal/?lang=en"))
        assertTrue(!isProtectedCaicaUrl("https://aip.caica.ru/%41NI%5FOfficial/Aip/"))
        assertTrue(isProtectedCaicaUrl("https://post.caica.ru/%70erson/?lang=en"))
        assertTrue(!isProtectedCaicaUrl("https://aip.caica.ru/%2541NI%255FOfficial/Aip/?q=has space"))
        assertTrue(!isProtectedCaicaUrl("https://post.caica.ru/rnkcdr/?lang=en"))
    }

    @Test
    fun detectsPdfDownloadsByMimeTypeOrContentDisposition() {
        assertTrue(isPdfDownload("https://post.caica.ru/download?id=123", "application/pdf"))
        assertTrue(isPdfDownload("https://post.caica.ru/download?id=123", "application/x-pdf"))
        assertTrue(isPdfDownload(
            "https://post.caica.ru/download?id=123",
            contentDisposition = "attachment; filename=\"chart.pdf\""
        ))
        assertTrue(isPdfDownload("https://post.caica.ru/files/chart.pdf?download=1"))
        assertTrue(!isPdfDownload(null, "application/pdf"))
        assertTrue(!isPdfDownload("http://post.caica.ru/files/chart.pdf"))
        assertTrue(!isPdfDownload("https://example.com/chart.pdf"))
        assertTrue(isPdfDownload(
            "https://www.caica.ru/ANI_Official/Aip/aip/enr/enr1/enr1.1.pdf"
        ))
        assertTrue(!isPdfDownload(
            "https://post.caica.ru/person/pb001/chart.pdf"
        ))
    }

    @Test
    fun acceptsTrustedCaicaSubdomainsForPublicBranches() {
        val html = """<ul><li><a href="https://post.caica.ru/rnkcdr/?lang=en">RNK Chart Collections</a></li></ul>"""

        val result = AipMenuRepository.parseSitemap(html)

        assertEquals(1, result.size)
        assertEquals("https://post.caica.ru/rnkcdr/?lang=en", result.single().url)
    }

    @Test
    fun blocksDeeplyEncodedAndMalformedProtectedPaths() {
        assertTrue(!isProtectedCaicaUrl(
            "https://www.caica.ru/%2525252541NI%252525255FOfficial/Aip/"
        ))
        assertTrue(isProtectedCaicaUrl(
            "https://post.caica.ru/%70erson/?lang=en"
        ))
        assertTrue(isProtectedCaicaUrl(
            "https://aip.caica.ru/ANI_Official%2/Aip/"
        ))
    }

    @Test
    fun limitsPdfDownloadsByActualStreamSize() {
        val content = ByteArray(32) { it.toByte() }
        val output = java.io.ByteArrayOutputStream()

        val copied = copyAipPdfContentWithLimit(
            content.inputStream(),
            output,
            maxBytes = 32L
        )

        assertEquals(32L, copied)
        assertEquals(content.toList(), output.toByteArray().toList())
    }

    @Test
    fun rejectsPdfDownloadsThatExceedTheConfiguredLimit() {
        val content = ByteArray(33) { it.toByte() }
        val output = java.io.ByteArrayOutputStream()

        val error = runCatching {
            copyAipPdfContentWithLimit(
                content.inputStream(),
                output,
                maxBytes = 32L
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertTrue(error?.message.orEmpty().contains("150 MB"))
    }

    @Test
    fun decodesHtmlEscapedQuerySeparators() {
        val html = """<ul><li><a href="/files/current.pdf?lang=en&amp;download=1">Current PDF</a></li></ul>"""

        val result = AipMenuRepository.parseSitemap(html)

        assertEquals(
            "https://aip.caica.ru/files/current.pdf?lang=en&download=1",
            result.single().url
        )
    }
}
