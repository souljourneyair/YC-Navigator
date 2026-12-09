package com.yc.navigator.ui.screens

import android.graphics.Bitmap
import android.text.Html
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.ScrollState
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import com.yc.navigator.data.AipPdfBookmark
import com.yc.navigator.data.AipPdfBookmarkStore
import java.util.UUID
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import kotlin.math.roundToInt

private const val AIP_BASE_URL = "https://www.caica.ru/common/AirInter/validaip/html/"

private data class AipMenuNode(
    val key: String,
    val title: String,
    val url: String,
    val children: List<AipMenuNode> = emptyList()
)

private data class AipMenuSearchResult(
    val node: AipMenuNode,
    val breadcrumb: String,
    val ancestorKeys: List<String>
)

private fun searchAipMenu(nodes: List<AipMenuNode>, query: String): List<AipMenuSearchResult> {
    val needle = query.trim()
    if (needle.isEmpty()) return emptyList()
    val results = mutableListOf<AipMenuSearchResult>()

    fun visit(items: List<AipMenuNode>, ancestors: List<AipMenuNode>) {
        items.forEach { node ->
            val path = ancestors + node
            // Search both the visible menu label and its linked CAICA path;
            // some aerodrome identifiers are present in the link target.
            if (node.title.contains(needle, ignoreCase = true) ||
                node.url.contains(needle, ignoreCase = true)
            ) {
                results += AipMenuSearchResult(
                    node = node,
                    breadcrumb = path.joinToString("  ›  ") { it.title },
                    ancestorKeys = ancestors.map { it.key }
                )
            }
            visit(node.children, path)
        }
    }

    visit(nodes, emptyList())
    return results
}

private class MutableAipMenuNode(
    val key: String,
    val title: String,
    val url: String
) {
    val children = mutableListOf<MutableAipMenuNode>()

    fun freeze(): AipMenuNode = AipMenuNode(
        key = key,
        title = title,
        url = url,
        children = children.map { it.freeze() }
    )
}

private object AipMenuRepository {
    fun load(languageTag: String): List<AipMenuNode> {
        // Always parse the English CAICA menu, regardless of the Android app language.
        val menuFile = "menueng.htm"
        val connection = (URL(AIP_BASE_URL + menuFile).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 25_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "YC-Navigator")
        }
        try {
            connection.connect()
            val charsetName = Regex("charset=([^;]+)", RegexOption.IGNORE_CASE)
                .find(connection.contentType.orEmpty())
                ?.groupValues?.getOrNull(1)
                ?.trim()
                ?.trim('"')
            val charset = runCatching {
                Charset.forName(charsetName ?: "UTF-8")
            }.getOrDefault(Charsets.UTF_8)
            val source = InputStreamReader(connection.inputStream, charset).use { it.readText() }
            return parseMenu(source)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseMenu(source: String): List<AipMenuNode> {
        val roots = mutableListOf<MutableAipMenuNode>()
        val stack = mutableListOf<MutableAipMenuNode>()
        val hasOpenCommand = Regex("""\bOpenTab\s*\(""", RegexOption.IGNORE_CASE).containsMatchIn(source)
        var insideMenu = !hasOpenCommand
        var itemIndex = 0

        // Parse commands from the complete source, not line-by-line: the CAICA
        // legacy menu may contain several commands on one line or split arguments.
        val commandPattern = Regex(
            """(?is)\b(OpenTab|ClosTab)\s*\(\s*\)\s*;|""" +
                """\bItemBegin\s*\(\s*["']([^"']+)["']\s*,\s*["']([^"']*)["']\s*,\s*["']([^"']*)["']\s*\)\s*;|""" +
                """\bItemLink\s*\(\s*["']([^"']*)["']\s*,\s*["']([^"']*)["']\s*\)\s*;|""" +
                """\b(ItemEnd)\s*\(\s*\)\s*;"""
        )

        for (match in commandPattern.findAll(source)) {
            when {
                match.groupValues[1].equals("OpenTab", ignoreCase = true) -> {
                    insideMenu = true
                }
                match.groupValues[1].equals("ClosTab", ignoreCase = true) -> {
                    break
                }
                match.groupValues[2].isNotEmpty() -> {
                    if (!insideMenu) continue
                    val id = match.groupValues[2]
                    val href = match.groupValues[3]
                    val title = cleanTitle(match.groupValues[4])
                    val parentKey = stack.lastOrNull()?.key ?: "root"
                    val nodeKey = parentKey + "/" + id + "-" + itemIndex++
                    val node = MutableAipMenuNode(nodeKey, title, resolveAipUrl(href))
                    if (stack.isEmpty()) roots += node else stack.last().children += node
                    stack += node
                }
                match.groups[5] != null -> {
                    if (!insideMenu) continue
                    val href = match.groupValues[5]
                    val title = cleanTitle(match.groupValues[6])
                    val parent = stack.lastOrNull()
                    val nodeKey = (parent?.key ?: "root") + "/link-" + itemIndex++
                    val node = MutableAipMenuNode(nodeKey, title, resolveAipUrl(href))
                    if (parent == null) roots += node else parent.children += node
                }
                match.groupValues[7].equals("ItemEnd", ignoreCase = true) -> {
                    if (insideMenu && stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
                }
            }
        }

        return roots.map { it.freeze() }
    }

    private fun cleanTitle(value: String): String =
        Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString().trim()

    private fun resolveAipUrl(path: String): String =
        if (path.isBlank()) "" else URL(URL(AIP_BASE_URL), path).toString()
}

@Composable
fun AipParserScreen(languageTag: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val menuTitle = stringResource(R.string.aip_parser_menu)
    val menuErrorText = stringResource(R.string.aip_parser_menu_error)
    val pdfErrorText = stringResource(R.string.aip_parser_pdf_error)

    var menuItems by remember { mutableStateOf<List<AipMenuNode>>(emptyList()) }
    var menuLoading by remember { mutableStateOf(true) }
    var menuError by remember { mutableStateOf<String?>(null) }
    var expandedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var savedExpandedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedTitle by rememberSaveable { mutableStateOf("AIP") }
    var selectedUrl by remember { mutableStateOf("") }
    var pdfUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var pdfFile by remember { mutableStateOf<File?>(null) }
    var pendingDownloadFile by remember { mutableStateOf<File?>(null) }
    var pdfLoading by remember { mutableStateOf(false) }
    var pdfError by remember { mutableStateOf<String?>(null) }
    var webLoading by remember { mutableStateOf(false) }
    var webError by remember { mutableStateOf<String?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var showBookmarksDrawer by remember { mutableStateOf(false) }
    var aipMenuQuery by rememberSaveable { mutableStateOf("") }
    var highlightedMenuKey by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingMenuScrollKey by remember { mutableStateOf<String?>(null) }
    val menuTreeScrollState = rememberScrollState()
    var menuTreeViewportTopPx by remember { mutableStateOf(0f) }
    val bookmarkStore = remember(context) { AipPdfBookmarkStore(context) }
    var aipBookmarks by remember(bookmarkStore) { mutableStateOf(bookmarkStore.load()) }
    var initialPdfPage by rememberSaveable { mutableStateOf(0) }
    var pageNavigationKey by rememberSaveable { mutableStateOf(0) }

    fun saveAipBookmarks(updated: List<AipPdfBookmark>) {
        aipBookmarks = updated
        bookmarkStore.save(updated)
    }

    suspend fun loadMenu() {
        menuLoading = true
        menuError = null
        runCatching {
            withContext(Dispatchers.IO) { AipMenuRepository.load(languageTag) }
        }.onSuccess { result ->
            menuItems = result
            val expansionPrefs = context.getSharedPreferences("aip_parser_menu_state", android.content.Context.MODE_PRIVATE)
            savedExpandedKeys = if (expansionPrefs.contains("expanded_keys")) {
                expansionPrefs.getStringSet("expanded_keys", emptySet())?.toSet().orEmpty()
            } else {
                // First launch: every section, including Circulars, starts collapsed.
                emptySet()
            }
            expandedKeys = savedExpandedKeys
            if (result.isEmpty()) menuError = menuErrorText
        }.onFailure {
            menuError = it.localizedMessage ?: menuErrorText
        }
        menuLoading = false
    }

    val aipMenuSearchResults = remember(menuItems, aipMenuQuery) {
        searchAipMenu(menuItems, aipMenuQuery)
    }

    val createPdfDocument = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destination ->
        val sourceFile = pendingDownloadFile
        pendingDownloadFile = null
        if (destination != null && sourceFile != null && sourceFile.isFile) {
            scope.launch {
                val saveResult = runCatching {
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(destination, "w")
                            ?: error("Unable to open destination")
                        output.use { target ->
                            sourceFile.inputStream().use { input -> input.copyTo(target) }
                        }
                    }
                }
                val message = if (saveResult.isSuccess) {
                    R.string.pdf_download_saved
                } else {
                    R.string.pdf_download_error
                }
                Toast.makeText(context, context.getString(message), Toast.LENGTH_LONG).show()
            }
        } else if (destination != null) {
            Toast.makeText(context, context.getString(R.string.pdf_download_error), Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(languageTag) { loadMenu() }

    LaunchedEffect(pdfUrl) {
        val target = pdfUrl ?: return@LaunchedEffect
        pdfLoading = true
        pdfError = null
        pdfFile = null
        runCatching {
            withContext(Dispatchers.IO) {
                val file = File(context.cacheDir, "aip-${target.hashCode()}.pdf")
                if (!file.exists() || file.length() == 0L) {
                    val connection = (URL(target).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 20_000
                        readTimeout = 45_000
                        setRequestProperty("User-Agent", "YC-Navigator")
                    }
                    try {
                        connection.connect()
                        connection.inputStream.use { input ->
                            file.outputStream().use { output -> input.copyTo(output) }
                        }
                    } finally {
                        connection.disconnect()
                    }
                }
                check(file.length() > 0L) { "Empty PDF response" }
                file
            }
        }.onSuccess { pdfFile = it }
            .onFailure { pdfError = it.localizedMessage ?: pdfErrorText }
        pdfLoading = false
    }

    val onPdfRequested = rememberUpdatedState<(String) -> Unit> { url ->
        selectedTitle = url.substringAfterLast('/').substringBefore('?').ifBlank { "PDF" }
        initialPdfPage = 0
        pageNavigationKey += 1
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
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(
                    modifier = Modifier
                        .width(320.dp)
                        .fillMaxHeight()
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = if (showBookmarksDrawer) stringResource(R.string.aip_parser_bookmarks) else menuTitle,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 18.dp)
                    )
                    androidx.compose.material3.HorizontalDivider()
                    when {
                        showBookmarksDrawer -> {
                            if (aipBookmarks.isEmpty()) {
                                Text(
                                    stringResource(R.string.aip_parser_bookmarks_empty),
                                    modifier = Modifier.padding(16.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                                ) {
                                    aipBookmarks.forEach { bookmark ->
                                        TextButton(
                                            onClick = {
                                                selectedTitle = bookmark.pdfTitle
                                                initialPdfPage = bookmark.pageIndex
                                                pageNavigationKey += 1
                                                pdfError = null
                                                pdfUrl = bookmark.pdfUrl
                                                scope.launch { drawerState.close() }
                                            },
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                        ) {
                                            Column(Modifier.fillMaxWidth()) {
                                                Text(
                                                    bookmark.title,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    "${bookmark.pdfTitle} · ${stringResource(R.string.aip_parser_bookmark_page, bookmark.pageIndex + 1)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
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
                            TextButton(onClick = { scope.launch { loadMenu() } }) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                        else -> Column(
                            modifier = Modifier.fillMaxSize()
                        ) {
                            OutlinedTextField(
                                value = aipMenuQuery,
                                onValueChange = { aipMenuQuery = it },
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
                                singleLine = true,
                                placeholder = { Text("Search AIP menu") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Search, contentDescription = "Search")
                                },
                                trailingIcon = {
                                    if (aipMenuQuery.isNotEmpty()) {
                                        IconButton(onClick = { aipMenuQuery = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                        }
                                    }
                                }
                            )
                            if (aipMenuQuery.isBlank()) {
                                Column(
                                    modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .onGloballyPositioned { coordinates ->
                                        menuTreeViewportTopPx = coordinates.positionInRoot().y
                                    }
                                    .verticalScroll(menuTreeScrollState)
                                ) {
                                    AipMenuTree(
                                        nodes = menuItems,
                                        level = 0,
                                        expandedKeys = expandedKeys,
                                        selectedUrl = selectedUrl,
                                        highlightedKey = highlightedMenuKey,
                                        pendingScrollKey = pendingMenuScrollKey,
                                        onScrollTargetPositioned = { key, rowTopInRoot ->
                                            if (pendingMenuScrollKey == key) {
                                                pendingMenuScrollKey = null
                                                val rowTopInViewport = rowTopInRoot - menuTreeViewportTopPx
                                                // Leave the selected row slightly below the viewport top so its parent remains visible.
                                                val desiredTopPx = with(density) { 48.dp.toPx() }
                                                val targetScroll = (menuTreeScrollState.value + rowTopInViewport - desiredTopPx)
                                                    .roundToInt()
                                                    .coerceAtLeast(0)
                                                scope.launch { menuTreeScrollState.animateScrollTo(targetScroll) }
                                            }
                                        },
                                        onToggle = { key ->
                                            val wasExpanded = key in expandedKeys
                                            val updatedKeys = if (wasExpanded) expandedKeys - key
                                            else expandedKeys + key
                                            expandedKeys = updatedKeys
                                            // Persist only the user's explicit toggle. Search may have
                                            // temporarily expanded other ancestors in expandedKeys.
                                            savedExpandedKeys = if (wasExpanded) savedExpandedKeys - key
                                            else savedExpandedKeys + key
                                            context.getSharedPreferences("aip_parser_menu_state", android.content.Context.MODE_PRIVATE)
                                                .edit()
                                                .putStringSet("expanded_keys", savedExpandedKeys.toSet())
                                                .apply()
                                        },
                                        onSelect = { node ->
                                            selectedTitle = node.title
                                            if (node.url.endsWith(".pdf", ignoreCase = true)) {
                                                initialPdfPage = 0
                                                pageNavigationKey += 1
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
                            } else {
                                Column(
                                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                                ) {
                                    if (aipMenuSearchResults.isEmpty()) {
                                        Text(
                                            "No matching AIP menu items",
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        aipMenuSearchResults.forEach { result ->
                                            TextButton(
                                                onClick = {
                                                    keyboardController?.hide()
                                                    focusManager.clearFocus()
                                                    val node = result.node
                                                    expandedKeys = expandedKeys + result.ancestorKeys + node.key
                                                    highlightedMenuKey = node.key
                                                    pendingMenuScrollKey = node.key
                                                    aipMenuQuery = ""
                                                    if (node.url.isNotBlank()) {
                                                        selectedTitle = node.title
                                                        if (node.url.endsWith(".pdf", ignoreCase = true)) {
                                                            initialPdfPage = 0
                                                            pageNavigationKey += 1
                                                            pdfUrl = node.url
                                                        } else {
                                                            pdfUrl = null
                                                            pdfFile = null
                                                            selectedUrl = node.url
                                                            webError = null
                                                            webLoading = true
                                                            webView?.loadUrl(node.url)
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)
                                            ) {
                                                Column(Modifier.fillMaxWidth()) {
                                                    Text(
                                                        result.node.title,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                    Text(
                                                        result.breadcrumb,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = {
                        showBookmarksDrawer = false
                        scope.launch { drawerState.open() }
                    }) {
                        Icon(Icons.Filled.Menu, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.aip_parser_menu))
                    }
                    Text(
                        text = selectedTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                    if (aipBookmarks.isNotEmpty()) {
                        IconButton(onClick = {
                            showBookmarksDrawer = true
                            scope.launch { drawerState.open() }
                        }) {
                            Text("🔖")
                        }
                    }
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
                            Text(stringResource(R.string.action_back))
                        }
                    }
                    pdfUrl != null && pdfFile != null -> PdfPagesViewer(
                        file = pdfFile!!,
                        modifier = Modifier.fillMaxSize(),
                        initialPage = initialPdfPage,
                        pageNavigationKey = pageNavigationKey,
                        bookmarkedPages = aipBookmarks
                            .filter { it.pdfUrl == pdfUrl }
                            .map { it.pageIndex }
                            .toSet(),
                        nextBookmarkNumber = aipBookmarks.count { it.pdfUrl == pdfUrl } + 1,
                        onToggleBookmark = { pageIndex, title ->
                            val targetUrl = pdfUrl.orEmpty()
                            if (targetUrl.isNotBlank()) {
                                val existing = aipBookmarks.firstOrNull {
                                    it.pdfUrl == targetUrl && it.pageIndex == pageIndex
                                }
                                val updated = if (title.isBlank()) {
                                    aipBookmarks.filterNot { it.id == existing?.id }
                                } else if (existing != null) {
                                    aipBookmarks.map {
                                        if (it.id == existing.id) it.copy(title = title) else it
                                    }
                                } else {
                                    aipBookmarks + AipPdfBookmark(
                                        id = UUID.randomUUID().toString(),
                                        pdfUrl = targetUrl,
                                        pdfTitle = selectedTitle,
                                        pageIndex = pageIndex,
                                        title = title
                                    )
                                }
                                saveAipBookmarks(updated)
                            }
                        },
                        onDownload = {
                            pdfFile?.let { sourceFile ->
                                pendingDownloadFile = sourceFile
                                val baseName = selectedTitle
                                    .replace(Regex("""[\\/:*?"<>|]"""), "_")
                                    .trim()
                                    .ifBlank { "AIP_document" }
                                val fileName = if (baseName.endsWith(".pdf", ignoreCase = true)) {
                                    baseName
                                } else {
                                    "$baseName.pdf"
                                }
                                createPdfDocument.launch(fileName)
                            }
                        }
                    )
                    selectedUrl.isBlank() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Select a page from Menu",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    else -> {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { viewContext ->
                                WebView(viewContext).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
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
                                            val target = uri.toString()
                                            if (uri.path?.endsWith(".pdf", ignoreCase = true) == true) {
                                                onPdfRequested.value(target)
                                                return true
                                            }
                                            return !uri.host.orEmpty().endsWith("caica.ru", ignoreCase = true)
                                        }

                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                            webLoading = true
                                            webError = null
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            webLoading = false
                                            if (url != null && pdfUrl == null) selectedUrl = url
                                            onWebPageChanged.value(view?.canGoBack() == true)
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: android.webkit.WebResourceError?
                                        ) {
                                            if (request?.isForMainFrame == true) {
                                                onWebError.value(error?.description?.toString() ?: "Page load failed")
                                            }
                                        }
                                    }
                                    webView = this
                                    loadUrl(selectedUrl)
                                }
                            },
                            update = { view ->
                                if (pdfUrl == null && view.url != selectedUrl) {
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
    highlightedKey: String?,
    pendingScrollKey: String?,
    onScrollTargetPositioned: (String, Float) -> Unit,
    onToggle: (String) -> Unit,
    onSelect: (AipMenuNode) -> Unit
) {
    nodes.forEach { node ->
        val expanded = node.key in expandedKeys
        val hasChildren = node.children.isNotEmpty()
        Row(
            modifier = Modifier
                .then(
                    if (highlightedKey == node.key) {
                        Modifier.border(2.dp, Color(0xFFFFC107), RoundedCornerShape(6.dp))
                    } else Modifier
                )
                .onGloballyPositioned { coordinates ->
                    if (pendingScrollKey == node.key) {
                        onScrollTargetPositioned(node.key, coordinates.positionInRoot().y)
                    }
                }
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
                highlightedKey = highlightedKey,
                pendingScrollKey = pendingScrollKey,
                onScrollTargetPositioned = onScrollTargetPositioned,
                onToggle = onToggle,
                onSelect = onSelect
            )
        }
    }
}
