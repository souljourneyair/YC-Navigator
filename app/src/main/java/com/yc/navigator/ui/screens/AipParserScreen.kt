package com.yc.navigator.ui.screens

import android.graphics.Bitmap
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.yc.navigator.R
import com.yc.navigator.ui.components.PdfPagesViewer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset

private const val AIP_BASE_URL = "https://aip.caica.ru/"
private const val AIP_SITEMAP_URL = "https://aip.caica.ru/map_sait/?lang=en"
private const val AIP_ADDITIONAL_SITEMAP_URL = "https://post.caica.ru/map_sait/?lang=en"
private const val AIP_HOME_URL = "https://www.caica.ru/ANI_Official/Aip/html/eng.htm"

internal const val MAX_AIP_PDF_BYTES = 150L * 1024L * 1024L

internal fun copyAipPdfContentWithLimit(
    input: java.io.InputStream,
    output: java.io.OutputStream,
    maxBytes: Long = MAX_AIP_PDF_BYTES
): Long {
    require(maxBytes >= 0L) { "Maximum PDF size cannot be negative" }
    val buffer = ByteArray(8 * 1024)
    var total = 0L
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        total += count
        check(total <= maxBytes) { "The PDF exceeds the 150 MB download limit." }
        output.write(buffer, 0, count)
    }
    return total
}

private val PUBLIC_CAICA_RESOURCE_PATHS = setOf(
    "/rnkcdr/",
    "/dnlddb_map/",
    "/dnlddb_mvl/",
    "/dnlddbch/",
    "/dnlddb_r/",
    "/operrnc/"
)

internal fun isProtectedCaicaUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val parsedUrl = runCatching { URL(url) }.getOrNull() ?: return false
    if (!isTrustedCaicaHost(parsedUrl.host)) return false
    // Decode path segments before checking them. Repeat to catch nested
    // percent-encoding without letting malformed query strings bypass the guard.
    var path = parsedUrl.path
    var decodePasses = 0
    while (true) {
        // Fail closed on malformed percent-encoding in a trusted CAICA path.
        val decoded = runCatching {
            java.net.URLDecoder.decode(path.replace("+", "%2B"), Charsets.UTF_8.name())
        }.getOrElse { return true }
        if (decoded == path) break
        path = decoded
        decodePasses++
        // Eight rounds cover deeply nested encodings; block anything still
        // encoded afterwards instead of allowing an obfuscated protected path.
        if (decodePasses >= 8) {
            if (Regex("%[0-9a-fA-F]{2}").containsMatchIn(path)) return true
            break
        }
    }
    // The official AIP entry point is intentionally allowed: if CAICA presents
    // a CAPTCHA, it must be rendered in WebView for the user to solve manually.
    // Only personal folders remain excluded from automatic navigation/downloads.
    return path.split('/').any { segment ->
        segment.equals("person", ignoreCase = true) ||
            segment.equals("personal", ignoreCase = true)
    }
}

internal fun isPdfDownload(
    url: String?,
    mimeType: String? = null,
    contentDisposition: String? = null
): Boolean {
    if (url.isNullOrBlank() || isProtectedCaicaUrl(url)) return false
    val uri = runCatching { URL(url) }.getOrNull() ?: return false
    if (!uri.protocol.equals("https", ignoreCase = true) || !isTrustedCaicaHost(uri.host)) {
        return false
    }
    return uri.path.endsWith(".pdf", ignoreCase = true) ||
        mimeType.orEmpty().contains("pdf", ignoreCase = true) ||
        contentDisposition.orEmpty().contains(".pdf", ignoreCase = true)
}

private fun isTrustedCaicaHost(host: String): Boolean =
    host.equals("caica.ru", ignoreCase = true) ||
        host.endsWith(".caica.ru", ignoreCase = true)

internal fun isAllowedCaicaBrowserUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val uri = runCatching { URL(url) }.getOrNull() ?: return false
    val allowedScheme = uri.protocol.equals("https", true) ||
        uri.protocol.equals("http", true)
    return allowedScheme &&
        isTrustedCaicaHost(uri.host) &&
        !isProtectedCaicaUrl(url)
}

private fun isValidPdf(file: File): Boolean {
    if (!file.isFile || file.length() <= 5L) return false
    return runCatching {
        file.inputStream().use { input ->
            val header = ByteArray(5)
            input.read(header) == 5 && String(header, Charsets.US_ASCII) == "%PDF-"
        }
    }.getOrDefault(false)
}

internal data class AipMenuNode(
    val key: String,
    val title: String,
    val url: String,
    val children: List<AipMenuNode> = emptyList()
)

private class MutableAipMenuNode(
    val key: String,
    var title: String,
    var url: String
) {
    val children = mutableListOf<MutableAipMenuNode>()

    fun freeze(): AipMenuNode = AipMenuNode(
        key = key,
        title = title,
        url = url,
        children = children.map { it.freeze() }
    )
}

internal fun parseAipFrameLinksJson(encodedResult: String?): List<AipMenuNode> {
    if (encodedResult.isNullOrBlank() || encodedResult == "null") return emptyList()
    return runCatching {
        val payload = org.json.JSONObject("""{"value":$encodedResult}""").getString("value")
        val array = org.json.JSONArray(payload)
        val seen = linkedSetOf<String>()
        fun parseItems(items: org.json.JSONArray, parentKey: String): List<AipMenuNode> =
            buildList {
                for (index in 0 until items.length()) {
                    val item = items.optJSONObject(index) ?: continue
                    val title = item.optString("title").trim()
                    val url = item.optString("url").trim()
                    val children = parseItems(
                        item.optJSONArray("children") ?: org.json.JSONArray(),
                        "$parentKey/$index"
                    )
                    val validUrl = url.isNotBlank() && isAllowedCaicaBrowserUrl(url) &&
                        !url.substringBefore('?').endsWith(".pdf", true) && seen.add(url)
                    if (title.isBlank() || (!validUrl && children.isEmpty())) continue
                    add(
                        AipMenuNode(
                            key = "$parentKey-$index",
                            title = title,
                            url = if (validUrl) url else "",
                            children = children
                        )
                    )
                }
            }
        parseItems(array, "frame-link")
    }.getOrDefault(emptyList())
}

private const val AIP_FRAME_LINKS_SCRIPT = """
(function() {
  var found = [], seenDocs = new Set(), fallback = [];
  function directChildren(element, tag) {
    return Array.prototype.filter.call(element.children || [], function(child) {
      return child.tagName && child.tagName.toLowerCase() === tag;
    });
  }
  function parseList(list, prefix) {
    return directChildren(list, 'li').map(function(li, index) {
      var anchor = directChildren(li, 'a')[0] || li.querySelector(':scope > a');
      var nested = directChildren(li, 'ul').map(function(ul, childIndex) {
        return parseList(ul, prefix + '-' + index + '-' + childIndex);
      }).reduce(function(all, nodes) { return all.concat(nodes); }, []);
      var title = anchor ? (anchor.innerText || anchor.textContent || '').replace(/\s+/g, ' ').trim() : '';
      var href = anchor ? (anchor.href || '') : '';
      if (!title && nested.length === 0) return null;
      return {title:title || 'Section', url:href, children:nested};
    }).filter(Boolean);
  }
  function scan(win) {
    try {
      var doc = win.document;
      var identity = doc && (doc.location.href + '|' + (win.name || ''));
      if (!doc || seenDocs.has(identity)) return;
      seenDocs.add(identity);
      var lists = Array.prototype.filter.call(doc.querySelectorAll('ul'), function(ul) {
        return !ul.parentElement || !ul.parentElement.closest('ul');
      });
      lists.forEach(function(ul, index) {
        var tree = parseList(ul, 'nav-' + index);
        if (tree.length) found = found.concat(tree);
      });
      Array.prototype.forEach.call(doc.querySelectorAll('a[href]'), function(a) {
        var title = (a.innerText || a.textContent || '').replace(/\s+/g, ' ').trim();
        if (title && a.href) fallback.push({title:title, url:a.href, children:[]});
      });
      Array.prototype.forEach.call(win.frames, function(frame) { scan(frame); });
    } catch (e) {}
  }
  scan(window);
  if (!found.length) found = fallback;
  return JSON.stringify(found);
})()
"""

internal object AipMenuRepository {
    fun load(): List<AipMenuNode> = listOf(
        AipMenuNode(
            key = "official-aip",
            title = "AIP",
            url = AIP_HOME_URL
        )
    )

    private fun loadSitemap(sitemapUrl: String): List<AipMenuNode> {
        var currentUrl = URL(sitemapUrl)
        var redirectCount = 0
        while (true) {
            check(currentUrl.protocol.equals("https", true) && isTrustedCaicaHost(currentUrl.host)) {
                "CAICA sitemap redirect left the trusted HTTPS domain"
            }
            val connection = (currentUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 25_000
                requestMethod = "GET"
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "YC-Navigator")
            }
            try {
                connection.connect()
                val status = connection.responseCode
                if (status in 300..399) {
                    check(redirectCount++ < 5) { "Too many CAICA sitemap redirects" }
                    val location = connection.getHeaderField("Location")
                        ?: error("CAICA sitemap redirect did not provide a destination")
                    currentUrl = URL(currentUrl, location)
                    continue
                }
                check(status in 200..299) {
                    when (status) {
                        401, 403 -> "The CAICA navigation catalogue is not publicly available."
                        404 -> "The CAICA navigation catalogue could not be found."
                        else -> "CAICA sitemap returned HTTP " + status
                    }
                }
                check(!connection.contentType.orEmpty().contains("application/pdf", true)) {
                    "CAICA returned a PDF instead of the navigation catalogue."
                }
                val charsetName = Regex("charset=([^;]+)", RegexOption.IGNORE_CASE)
                    .find(connection.contentType.orEmpty())
                    ?.groupValues?.getOrNull(1)
                    ?.trim()
                    ?.trim('\"')
                val charset = runCatching {
                    Charset.forName(charsetName ?: "UTF-8")
                }.getOrDefault(Charsets.UTF_8)
                val source = InputStreamReader(connection.inputStream, charset).use { it.readText() }
                return parseSitemap(source, currentUrl.toString())
            } finally {
                connection.disconnect()
            }
        }
    }

    internal fun extractPublicSupplementaryResources(
        nodes: List<AipMenuNode>
    ): List<AipMenuNode> {
        val found = linkedMapOf<String, AipMenuNode>()
        fun visit(node: AipMenuNode) {
            val path = runCatching { URL(node.url).path }.getOrDefault("")
            val normalizedPath = if (path.endsWith("/")) path else path + "/"
            if (normalizedPath.lowercase() in PUBLIC_CAICA_RESOURCE_PATHS) {
                val resourceKey = normalizedPath.lowercase()
                if (resourceKey !in found) {
                    found[resourceKey] = node.copy(
                        key = "public-" + found.size,
                        children = emptyList()
                    )
                }
            }
            node.children.forEach(::visit)
        }
        nodes.forEach(::visit)
        return found.values.toList()
    }
    internal fun parseSitemap(
        source: String,
        baseUrl: String = AIP_SITEMAP_URL
    ): List<AipMenuNode> {
        val roots = mutableListOf<MutableAipMenuNode>()
        val stack = mutableListOf<MutableAipMenuNode>()
        val seenUrls = mutableSetOf<String>()
        var index = 0
        val tokens = Regex(
            """(?is)<\s*(/?)\s*li\b[^>]*>|<\s*a\b([^>]*)>(.*?)</\s*a\s*>"""
        )

        for (match in tokens.findAll(source)) {
            val liClosing = match.groupValues[1] == "/"
            val attributes = match.groupValues[2]
            val anchorText = match.groupValues[3]

            if (attributes.isEmpty() && anchorText.isEmpty()) {
                if (liClosing && stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
                else if (!liClosing) {
                    val parent = stack.lastOrNull()
                    val node = MutableAipMenuNode(
                        key = (parent?.key ?: "root") + "/item-" + index++,
                        title = "",
                        url = ""
                    )
                    if (parent == null) roots += node else parent.children += node
                    stack += node
                }
                continue
            }

            val href = Regex(
                """(?is)\bhref\s*=\s*(?:"([^"]*)"|\'([^\']*)\'|([^\s>]+))"""
            ).find(attributes)?.let {
                it.groupValues.drop(1).firstOrNull { value -> value.isNotEmpty() }.orEmpty()
            }.orEmpty().replace("&amp;", "&", ignoreCase = true)
            if (href.isBlank() || href.startsWith("#") ||
                href.startsWith("javascript:", true) || href.startsWith("mailto:", true)) continue

            val resolved = runCatching { URL(URL(baseUrl), href).toString() }.getOrNull() ?: continue
            val uri = runCatching { URL(resolved) }.getOrNull() ?: continue
            if (!uri.protocol.equals("https", true) || !isTrustedCaicaHost(uri.host)) continue
            // CAICA explicitly marks Official Aeronautical Information folders
            // as registered-user-only. Never put those links in the public tree.
            if (isProtectedCaicaUrl(resolved)) continue
            if (!seenUrls.add(resolved)) continue

            val title = cleanTitle(anchorText)
            if (title.isBlank()) continue
            val parent = stack.lastOrNull()
            if (parent != null && parent.title.isBlank()) {
                parent.title = title
                parent.url = resolved
            } else {
                val node = MutableAipMenuNode(
                    key = (parent?.key ?: "root") + "/link-" + index++,
                    title = title,
                    url = resolved
                )
                if (parent == null) roots += node else parent.children += node
            }
        }

        fun freezeVisible(node: MutableAipMenuNode): AipMenuNode? {
            val children = node.children.mapNotNull(::freezeVisible)
            val title = cleanTitle(node.title)
            if (title.isBlank() && children.isEmpty()) return null
            return AipMenuNode(
                key = node.key,
                title = title.ifBlank { "Section" },
                url = node.url,
                children = children
            )
        }

        return roots.mapNotNull(::freezeVisible)
    }

    private fun cleanTitle(value: String): String =
        value.replace(Regex("(?is)<[^>]*>"), "")
            .replace("&nbsp;", " ", ignoreCase = true)
            .replace("&amp;", "&", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
            .replace("&#39;", "'", ignoreCase = true)
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
            .trim()
}

@Composable
fun AipParserScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val menuTitle = "Menu"
    val menuErrorText = "Could not load the AIP navigation structure"
    val pdfErrorText = "Could not load the PDF"

    var menuItems by remember { mutableStateOf<List<AipMenuNode>>(emptyList()) }
    var menuLoading by remember { mutableStateOf(true) }
    var menuError by remember { mutableStateOf<String?>(null) }
    var expandedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedTitle by rememberSaveable { mutableStateOf("Select a section") }
    var selectedUrl by rememberSaveable { mutableStateOf("") }
    var pdfUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var pdfFile by remember { mutableStateOf<File?>(null) }
    var pdfLoading by remember { mutableStateOf(false) }
    var pdfError by remember { mutableStateOf<String?>(null) }
    var webLoading by remember { mutableStateOf(false) }
    var webError by remember { mutableStateOf<String?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var menuWebView by remember { mutableStateOf<WebView?>(null) }

    fun loadMenu() {
        menuLoading = true
        menuError = null
        menuItems = emptyList()
        menuWebView?.let { sourceView ->
            sourceView.stopLoading()
            sourceView.loadUrl(AIP_HOME_URL)
        } ?: run {
            menuError = menuErrorText
            menuLoading = false
        }
    }

    LaunchedEffect(pdfUrl) {
        val target = pdfUrl ?: return@LaunchedEffect
        pdfLoading = true
        pdfError = null
        pdfFile = null
        // Download only anonymously accessible public documents.
        // No login flow, credentials, or session cookies are used.
        runCatching {
            withContext(Dispatchers.IO) {
                val cacheKey = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(target.toByteArray(Charsets.UTF_8))
                    .joinToString("") { byte -> "%02x".format(byte) }
                val file = File(context.cacheDir, "aip-$cacheKey.pdf")
                if (!isValidPdf(file)) {
                    file.delete()
                    val temporaryFile = File(context.cacheDir, "aip-$cacheKey.pdf.part")
                    temporaryFile.delete()
                    var currentUrl = URL(target)
                    var redirectCount = 0
                    try {
                        while (true) {
                            check(currentUrl.protocol.equals("https", ignoreCase = true) &&
                                isTrustedCaicaHost(currentUrl.host) &&
                                !isProtectedCaicaUrl(currentUrl.toString())) {
                                "PDF URL or redirect is outside the public CAICA HTTPS catalogue"
                            }
                            val connection = (currentUrl.openConnection() as HttpURLConnection).apply {
                                connectTimeout = 20_000
                                readTimeout = 45_000
                                instanceFollowRedirects = false
                                setRequestProperty("User-Agent", "YC-Navigator")
                            }
                            try {
                                connection.connect()
                                val status = connection.responseCode
                                if (status in 300..399) {
                                    check(redirectCount++ < 5) { "Too many PDF redirects" }
                                    val location = connection.getHeaderField("Location")
                                        ?: error("PDF redirect did not provide a destination")
                                    currentUrl = URL(currentUrl, location)
                                    continue
                                }
                                check(status in 200..299) {
                                    when (status) {
                                        401, 403 -> "This document is not publicly available. CAICA requires registration."
                                        404 -> "This document is no longer available on the CAICA server."
                                        else -> "CAICA returned HTTP $status"
                                    }
                                }
                                val contentLength = connection.contentLengthLong
                                check(contentLength < 0L || contentLength <= MAX_AIP_PDF_BYTES) {
                                    "The PDF exceeds the 150 MB download limit."
                                }
                                connection.inputStream.use { input ->
                                    temporaryFile.outputStream().buffered().use { output ->
                                        val header = ByteArray(5)
                                        var offset = 0
                                        while (offset < header.size) {
                                            val count = input.read(header, offset, header.size - offset)
                                            if (count < 0) break
                                            offset += count
                                        }
                                        check(offset == 5 && String(header, Charsets.US_ASCII) == "%PDF-") {
                                            "The requested resource is not a publicly accessible PDF."
                                        }
                                        output.write(header)
                                        copyAipPdfContentWithLimit(
                                            input,
                                            output,
                                            MAX_AIP_PDF_BYTES - header.size
                                        )
                                    }
                                }
                                break
                            } finally {
                                connection.disconnect()
                            }
                        }
                        check(temporaryFile.length() > 5L) { "Empty PDF response" }
                        check(temporaryFile.renameTo(file)) { "Could not save the downloaded PDF" }
                    } finally {
                        temporaryFile.delete()
                    }
                }
                check(isValidPdf(file)) { "The downloaded file is not a valid PDF" }
                file
            }
        }.onSuccess { pdfFile = it }
            .onFailure { pdfError = it.localizedMessage ?: pdfErrorText }
        pdfLoading = false
    }

    val onPdfRequested = rememberUpdatedState<(String) -> Unit> { url ->
        selectedTitle = url.substringAfterLast('/').substringBefore('?').ifBlank { "PDF" }
        pdfUrl = url
        webView?.stopLoading()
    }
    val onWebError = rememberUpdatedState<(String) -> Unit> { message ->
        webError = message
        webLoading = false
    }
    val onWebPageChanged = rememberUpdatedState<(Boolean) -> Unit> { value ->
        canGoBack = value
    }

    BackHandler(enabled = drawerState.isOpen || pdfUrl != null || canGoBack) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            pdfUrl != null -> {
                pdfUrl = null
                pdfFile = null
                pdfError = null
            }
            canGoBack -> webView?.goBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.stopLoading()
            webView?.destroy()
            webView = null
            menuWebView?.stopLoading()
            menuWebView?.destroy()
            menuWebView = null
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = false,
        drawerContent = {
            ModalDrawerSheet {
                Column(
                    modifier = Modifier
                        .width(320.dp)
                        .fillMaxHeight()
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = menuTitle,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 18.dp)
                    )
                    androidx.compose.material3.HorizontalDivider()
                    when {
                        menuLoading -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                        menuError != null -> Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(menuError ?: menuErrorText, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = { loadMenu() }) {
                                Text("Retry")
                            }
                        }
                        else -> Column(
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        ) {
                            AipMenuTree(
                                nodes = menuItems,
                                level = 0,
                                expandedKeys = expandedKeys,
                                selectedUrl = selectedUrl,
                                onToggle = { key ->
                                    expandedKeys = if (key in expandedKeys) expandedKeys - key
                                    else expandedKeys + key
                                },
                                onSelect = { node ->
                                    selectedTitle = node.title
                                    if (runCatching { URL(node.url).path.endsWith(".pdf", ignoreCase = true) }.getOrDefault(false)) {
                                        pdfUrl = node.url
                                    } else if (node.url.isNotBlank()) {
                                        pdfUrl = null
                                        pdfFile = null
                                        selectedUrl = node.url
                                        webError = null
                                        webLoading = true
                                        webView?.loadUrl(node.url)
                                    }
                                    scope.launch { drawerState.close() }
                                }
                            )
                        }
                    }
                }
            }
        }
    ) {
        Column(Modifier.fillMaxSize()) {
            // Load the CAICA frameset in an invisible WebView for menu extraction only.
            // The original website navigation must never appear in the content viewer.
            AndroidView(
                modifier = Modifier.size(1.dp),
                factory = { viewContext ->
                    WebView(viewContext).apply {
                        visibility = android.view.View.INVISIBLE
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val uri = request?.url ?: return false
                                return !isAllowedCaicaBrowserUrl(uri.toString())
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (view == null || url != AIP_HOME_URL) return
                                view.postDelayed({
                                    view.evaluateJavascript(AIP_FRAME_LINKS_SCRIPT) { result ->
                                        val extracted = parseAipFrameLinksJson(result)
                                        if (extracted.isNotEmpty()) {
                                            menuItems = extracted
                                            expandedKeys = emptySet()
                                            menuError = null
                                        } else {
                                            menuError = menuErrorText
                                        }
                                        menuLoading = false
                                    }
                                }, 1200L)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: android.webkit.WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    menuError = menuErrorText
                                    menuLoading = false
                                }
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: android.webkit.WebResourceResponse?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    menuError = menuErrorText
                                    menuLoading = false
                                }
                            }
                        }
                        menuWebView = this
                        loadUrl(AIP_HOME_URL)
                    }
                },
                update = { },
                onRelease = { sourceView ->
                    sourceView.stopLoading()
                    sourceView.destroy()
                    if (menuWebView === sourceView) menuWebView = null
                }
            )
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { scope.launch { drawerState.open() } }) {
                        Icon(Icons.Filled.Menu, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Menu")
                    }
                    Text(
                        text = selectedTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                }
            }

            Box(Modifier.fillMaxSize()) {
                when {
                    pdfUrl != null && pdfLoading -> Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                    pdfUrl != null && pdfError != null -> Column(
                        Modifier.fillMaxSize().padding(20.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(pdfError ?: pdfErrorText, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { pdfUrl = null; pdfError = null }) {
                            Text("Back")
                        }
                    }
                    pdfUrl != null && pdfFile != null -> PdfPagesViewer(
                        file = pdfFile!!,
                        modifier = Modifier.fillMaxSize()
                    )
                    selectedUrl.isBlank() -> Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Select a section from Menu",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { viewContext ->
                                WebView(viewContext).apply {
                                    // CAICA may require an interactive CAPTCHA. Keep JavaScript,
                                    // DOM storage and cookies enabled so the challenge can render
                                    // and the user can complete it in this WebView.
                                    val cookieManager = android.webkit.CookieManager.getInstance()
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    // The legacy CAICA frameset may embed HTTP frames inside
                                    // its HTTPS entry page. Compatibility mode allows those
                                    // same-site legacy resources to render in WebView.
                                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                    settings.builtInZoomControls = true
                                    settings.displayZoomControls = false
                                    settings.useWideViewPort = true
                                    settings.loadWithOverviewMode = true
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val uri = request?.url ?: return false
                                            if (!isAllowedCaicaBrowserUrl(uri.toString())) {
                                                return true
                                            }
                                            val target = uri.toString()
                                            if (isPdfDownload(target)) {
                                                onPdfRequested.value(target)
                                                return true
                                            }
                                            return false
                                        }

                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                            webLoading = true
                                            webError = null
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            webLoading = false
                                            if (url != null && pdfUrl == null) selectedUrl = url
                                            onWebPageChanged.value(view?.canGoBack() == true)
                                            // Navigation extraction is handled by the hidden source WebView.
                                        }

                                        override fun onReceivedHttpError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            errorResponse: android.webkit.WebResourceResponse?
                                        ) {
                                            if (request?.isForMainFrame == true) {
                                                val status = errorResponse?.statusCode ?: 0
                                                val message = when (status) {
                                                    401, 403 -> "This section is not publicly available. CAICA requires registration."
                                                    404 -> "This CAICA page is no longer available."
                                                    else -> "CAICA could not load this page (HTTP $status)."
                                                }
                                                onWebError.value(message)
                                            }
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: android.webkit.WebResourceError?
                                        ) {
                                            if (request?.isForMainFrame == true) {
                                                onWebError.value("Unable to load this public CAICA page. Check your connection and try again.")
                                            }
                                        }
                                    }
                                    setDownloadListener { url, _, contentDisposition, mimeType, _ ->
                                        if (isPdfDownload(url, mimeType, contentDisposition)) {
                                            onPdfRequested.value(url.orEmpty())
                                        } else {
                                            onWebError.value("This file type cannot be opened in the AIP Parser.")
                                        }
                                    }
                                    webView = this
                                    cookieManager.setAcceptCookie(true)
                                    cookieManager.setAcceptThirdPartyCookies(this, true)
                                    if (selectedUrl.isNotBlank()) loadUrl(selectedUrl)
                                }
                            },
                            update = { view ->
                                if (selectedUrl.isNotBlank() && pdfUrl == null && view.url != selectedUrl) {
                                    view.loadUrl(selectedUrl)
                                }
                            },
                            onRelease = { releasedView ->
                                releasedView.stopLoading()
                                releasedView.destroy()
                                if (webView === releasedView) webView = null
                            }
                        )
                        if (webLoading) {
                            Box(
                                Modifier.fillMaxWidth().padding(12.dp).zIndex(1f),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            }
                        }
                        if (webError != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                modifier = Modifier.align(Alignment.Center).padding(20.dp)
                            ) {
                                Text(
                                    text = webError ?: "",
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(16.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AipMenuTree(
    nodes: List<AipMenuNode>,
    level: Int,
    expandedKeys: Set<String>,
    selectedUrl: String,
    onToggle: (String) -> Unit,
    onSelect: (AipMenuNode) -> Unit
) {
    nodes.forEach { node ->
        val expanded = node.key in expandedKeys
        val hasChildren = node.children.isNotEmpty()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = (level * 12).dp)
                .clickable {
                    if (node.url.isNotBlank()) onSelect(node)
                    else if (hasChildren) onToggle(node.key)
                }
                .padding(vertical = 2.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = node.title,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp, horizontal = 6.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = if (node.url == selectedUrl) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (node.url == selectedUrl) FontWeight.SemiBold else FontWeight.Normal
            )
            if (hasChildren) {
                IconButton(onClick = { onToggle(node.key) }) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null
                    )
                }
            }
        }
        if (expanded && hasChildren) {
            AipMenuTree(
                nodes = node.children,
                level = level + 1,
                expandedKeys = expandedKeys,
                selectedUrl = selectedUrl,
                onToggle = onToggle,
                onSelect = onSelect
            )
        }
    }
}
