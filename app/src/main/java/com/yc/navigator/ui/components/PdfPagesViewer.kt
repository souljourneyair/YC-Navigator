package com.yc.navigator.ui.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yc.navigator.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

private const val BASE_RENDER_SCALE = 2f
private const val MAX_RENDER_SCALE = 6f
private const val MAX_ZOOM = 4f
private const val RENDER_DEBOUNCE_MS = 300L

@Composable
fun PdfPagesViewer(
    file: File,
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
    pageNavigationKey: Int = 0,
    bookmarkedPages: Set<Int> = emptySet(),
    nextBookmarkNumber: Int = 1,
    onToggleBookmark: (Int, String) -> Unit = { _, _ -> },
    onDownload: (() -> Unit)? = null
) {
    var pages by remember(file.path) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var loading by remember(file.path) { mutableStateOf(true) }
    var failed by remember(file.path) { mutableStateOf(false) }
    var attempt by remember(file.path) { mutableIntStateOf(0) }
    var zoom by remember(file.path) { mutableStateOf(1f) }
    var renderScale by remember(file.path) { mutableStateOf(BASE_RENDER_SCALE) }
    val renderMutex = remember(file.path) { Mutex() }
    val context = LocalContext.current
    val downloadDescription = stringResource(R.string.pdf_download)
    val listState = rememberLazyListState()
    // Select the page with the largest visible vertical area in the viewport.
    // A small sliver of the previous page must not make it the active page.
    val currentPageIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            layoutInfo.visibleItemsInfo
                .maxByOrNull { item ->
                    val visibleTop = maxOf(item.offset, layoutInfo.viewportStartOffset)
                    val visibleBottom = minOf(
                        item.offset + item.size,
                        layoutInfo.viewportEndOffset
                    )
                    (visibleBottom - visibleTop).coerceAtLeast(0)
                }
                ?.index ?: 0
        }
    }
    val currentPageBookmarked = currentPageIndex in bookmarkedPages
    var pageTexts by remember(file.path) { mutableStateOf<List<String>?>(null) }
    var textExtractionFailed by remember(file.path) { mutableStateOf(false) }
    var searchOpen by remember(file.path) { mutableStateOf(false) }
    var toolsPanelVisible by remember(file.path) { mutableStateOf(false) }
    var searchQuery by remember(file.path) { mutableStateOf("") }
    var searchMatches by remember(file.path) { mutableStateOf<List<PdfTextMatch>>(emptyList()) }
    var searchHighlights by remember(file.path) { mutableStateOf<List<PdfTextHighlight>>(emptyList()) }
    var selectedMatchIndex by remember(file.path) { mutableIntStateOf(0) }
    var bookmarkDialogVisible by remember(file.path) { mutableStateOf(false) }
    var bookmarkName by remember(file.path) { mutableStateOf(TextFieldValue("")) }
    val bookmarkNameFocusRequester = remember { FocusRequester() }
    val defaultBookmarkName = stringResource(R.string.pdf_bookmark_default_name, nextBookmarkNumber)

    LaunchedEffect(bookmarkDialogVisible) {
        if (bookmarkDialogVisible) {
            bookmarkNameFocusRequester.requestFocus()
        }
    }

    LaunchedEffect(file.path, pageNavigationKey, pages.size, loading) {
        if (!loading && pageNavigationKey > 0 && pages.isNotEmpty()) {
            listState.animateScrollToItem(initialPage.coerceIn(pages.indices))
        }
    }

    LaunchedEffect(file.path, attempt) {
        loading = true
        failed = false
        runCatching {
            withContext(Dispatchers.IO) { renderPdf(file, BASE_RENDER_SCALE) }
        }.onSuccess { bitmaps ->
            pages = bitmaps
            renderScale = BASE_RENDER_SCALE
            loading = false
        }.onFailure {
            failed = true
            loading = false
        }
    }

    LaunchedEffect(file.path) {
        pageTexts = null
        textExtractionFailed = false
        runCatching {
            withContext(Dispatchers.IO) { extractPdfPageTexts(context, file) }
        }.onSuccess { extracted ->
            pageTexts = extracted
        }.onFailure {
            textExtractionFailed = true
        }
    }

    LaunchedEffect(file.path, searchQuery) {
        searchHighlights = if (searchQuery.isBlank()) {
            emptyList()
        } else {
            runCatching {
                withContext(Dispatchers.IO) {
                    extractPdfTextHighlights(context, file, searchQuery)
                }
            }.getOrDefault(emptyList())
        }
    }

    LaunchedEffect(file.path, searchQuery, pageTexts) {
        val extracted = pageTexts ?: return@LaunchedEffect
        searchMatches = withContext(Dispatchers.Default) {
            findPdfTextMatches(extracted, searchQuery)
        }
        selectedMatchIndex = 0
    }

    LaunchedEffect(searchMatches, selectedMatchIndex, loading, pages.size) {
        if (!loading) {
            searchMatches.getOrNull(selectedMatchIndex)
                ?.takeIf { it.pageIndex in pages.indices }
                ?.let { match -> listState.animateScrollToItem(match.pageIndex) }
        }
    }

    LaunchedEffect(file.path, zoom) {
        delay(RENDER_DEBOUNCE_MS)
        val target = (BASE_RENDER_SCALE * zoom).coerceAtMost(MAX_RENDER_SCALE)
        if (target <= renderScale) return@LaunchedEffect
        renderMutex.withLock {
            if (target <= renderScale) return@withLock
            runCatching {
                withContext(Dispatchers.IO) { renderPdf(file, target) }
            }.onSuccess { bitmaps ->
                pages = bitmaps
                renderScale = target
            }
        }
    }

    DisposableEffect(file.path) {
        onDispose {
            pages.forEach { bitmap ->
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    when {
        loading -> Box(
            modifier = modifier,
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.pdf_loading))
            }
        }

        failed -> Box(
            modifier = modifier,
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.pdf_open_error))
                Spacer(Modifier.height(12.dp))
                Button(onClick = { attempt += 1 }) {
                    Text(stringResource(R.string.action_retry))
                }
            }
        }

        else -> BoxWithConstraints(modifier = modifier) {
            val viewportWidth = maxWidth
            val horizontalPaddingPx = with(LocalDensity.current) { 16.dp.toPx() }
            val horizontalScroll = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (searchOpen) {
                            searchOpen = false
                            toolsPanelVisible = false
                        } else {
                            toolsPanelVisible = !toolsPanelVisible
                        }
                    }
                    .horizontalScroll(horizontalScroll)
                    .pinchToZoom { factor, previousCentroid, centroid ->
                        val oldZoom = zoom
                        val newZoom = (oldZoom * factor).coerceIn(1f, MAX_ZOOM)
                        if (newZoom != oldZoom) {
                            val appliedFactor = newZoom / oldZoom
                            val layoutInfo = listState.layoutInfo
                            val viewportStart = layoutInfo.viewportStartOffset.toFloat()
                            val anchorY = previousCentroid.y + viewportStart
                            val anchorItem = layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                anchorY >= item.offset && anchorY <= item.offset + item.size
                            }
                            val anchorPage = anchorItem?.index
                            val anchorFraction = anchorItem?.let { item ->
                                ((anchorY - item.offset) / item.size.toFloat()).coerceIn(0f, 1f)
                            }
                            val oldItemSize = anchorItem?.size
                            val documentX = horizontalScroll.value + previousCentroid.x - horizontalPaddingPx
                            val targetX = (
                                horizontalPaddingPx + documentX * appliedFactor - centroid.x
                            ).roundToInt()

                            // Process each pinch event sequentially. This prevents several
                            // asynchronous corrections from racing and moving the page away
                            // from the fingers during a continuous gesture.
                            zoom = newZoom
                            withFrameNanos { }
                            withFrameNanos { }
                            horizontalScroll.scrollTo(
                                targetX.coerceIn(0, horizontalScroll.maxValue)
                            )
                            if (anchorPage != null && anchorFraction != null && oldItemSize != null) {
                                val newItemSize = listState.layoutInfo.visibleItemsInfo
                                    .firstOrNull { it.index == anchorPage }
                                    ?.size
                                    ?: (oldItemSize * appliedFactor).roundToInt()
                                val desiredItemTop = centroid.y - anchorFraction * newItemSize
                                // LazyColumn item offsets are measured from the content
                                // edge; scrollToItem(0) keeps the first item after top padding.
                                // viewportStartOffset is negative when top content padding exists.
                                val targetScrollOffset = (
                                    -viewportStart - desiredItemTop
                                ).roundToInt()
                                listState.scrollToItem(anchorPage, targetScrollOffset)
                            }
                        }
                    }
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .width(viewportWidth * zoom)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(pages) { pageIndex, bitmap ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(4.dp),
                            color = Color.White,
                            shadowElevation = 4.dp
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(
                                            bitmap.width.toFloat() / bitmap.height.toFloat()
                                        ),
                                    contentScale = ContentScale.Fit
                                )
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(
                                            bitmap.width.toFloat() / bitmap.height.toFloat()
                                        )
                                ) {
                                    val pageHighlights = searchHighlights.filter { it.pageIndex == pageIndex }
                                    pageHighlights.forEach { highlight ->
                                        val isCurrent = highlight.matchIndex == selectedMatchIndex
                                        drawRect(
                                            color = Color(0xFFFFD600).copy(alpha = if (isCurrent) 0.68f else 0.46f),
                                            topLeft = Offset(highlight.left * size.width, highlight.top * size.height),
                                            size = Size(
                                                ((highlight.right - highlight.left) * size.width).coerceAtLeast(1f),
                                                ((highlight.bottom - highlight.top) * size.height).coerceAtLeast(2f)
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (searchOpen) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(8.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text(stringResource(R.string.pdf_search_hint)) }
                            )
                            IconButton(onClick = {
                                searchQuery = ""
                                searchOpen = false
                                toolsPanelVisible = false
                            }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.action_close)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val previousDescription = stringResource(R.string.pdf_search_previous)
                            val nextDescription = stringResource(R.string.pdf_search_next)
                            val status = when {
                                pageTexts == null && !textExtractionFailed ->
                                    stringResource(R.string.pdf_search_loading)
                                textExtractionFailed ->
                                    stringResource(R.string.pdf_search_error)
                                searchQuery.isBlank() ->
                                    stringResource(R.string.pdf_search_enter_word)
                                pageTexts?.all { it.isBlank() } == true ->
                                    stringResource(R.string.pdf_search_no_text)
                                searchMatches.isEmpty() ->
                                    stringResource(R.string.pdf_search_not_found)
                                else -> stringResource(
                                    R.string.pdf_search_count,
                                    selectedMatchIndex + 1,
                                    searchMatches.size,
                                    searchMatches[selectedMatchIndex].pageIndex + 1
                                )
                            }
                            Text(
                                text = status,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                enabled = searchMatches.isNotEmpty(),
                                onClick = {
                                    selectedMatchIndex =
                                        (selectedMatchIndex - 1 + searchMatches.size) % searchMatches.size
                                }
                            ) {
                                Text(
                                    text = "‹",
                                    style = MaterialTheme.typography.headlineMedium,
                                    modifier = Modifier.semantics {
                                        contentDescription = previousDescription
                                    }
                                )
                            }
                            IconButton(
                                enabled = searchMatches.isNotEmpty(),
                                onClick = {
                                    selectedMatchIndex = (selectedMatchIndex + 1) % searchMatches.size
                                }
                            ) {
                                Text(
                                    text = "›",
                                    style = MaterialTheme.typography.headlineMedium,
                                    modifier = Modifier.semantics {
                                        contentDescription = nextDescription
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (bookmarkDialogVisible) {
                AlertDialog(
                    onDismissRequest = { bookmarkDialogVisible = false },
                    title = { Text(stringResource(R.string.pdf_bookmark_dialog_title)) },
                    text = {
                        OutlinedTextField(
                            value = bookmarkName,
                            onValueChange = { bookmarkName = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(bookmarkNameFocusRequester),
                            singleLine = true
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val title = bookmarkName.text.trim().ifEmpty { defaultBookmarkName }
                                onToggleBookmark(currentPageIndex, title)
                                bookmarkDialogVisible = false
                            }
                        ) {
                            Text(stringResource(R.string.action_save))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { bookmarkDialogVisible = false }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    }
                )
            }

            AnimatedVisibility(
                visible = toolsPanelVisible && !searchOpen,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (currentPageBookmarked) {
                                    onToggleBookmark(currentPageIndex, "")
                                } else {
                                    bookmarkName = TextFieldValue(
                                        text = defaultBookmarkName,
                                        selection = TextRange(0, defaultBookmarkName.length)
                                    )
                                    bookmarkDialogVisible = true
                                }
                            }
                        ) {
                            Text(
                                text = "🔖",
                                fontSize = 20.sp,
                                color = if (currentPageBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = {
                                toolsPanelVisible = false
                                searchOpen = true
                            }
                        ) {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = stringResource(R.string.pdf_search)
                            )
                        }
                        if (onDownload != null) {
                            IconButton(onClick = { onDownload.invoke() }) {
                                Text(
                                    text = "↓",
                                    fontSize = 24.sp,
                                    modifier = Modifier.semantics {
                                        contentDescription = downloadDescription
                                    }
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = toolsPanelVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
            ) {
                ZoomBar(
                    zoom = zoom,
                    onZoomOut = {
                        zoom = (zoom - 0.5f).coerceAtLeast(1f)
                    },
                    onZoomIn = {
                        zoom = (zoom + 0.5f).coerceAtMost(MAX_ZOOM)
                    },
                    onReset = {
                        zoom = 1f
                    }
                )
            }
        }
    }
}

@Composable
private fun ZoomBar(
    modifier: Modifier = Modifier,
    zoom: Float,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onReset: () -> Unit
) {
    val zoomOutDescription = stringResource(R.string.action_zoom_out)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            IconButton(
                onClick = onZoomOut,
                enabled = zoom > 1f
            ) {
                Text(
                    text = "−",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics {
                        contentDescription = zoomOutDescription
                    }
                )
            }
            TextButton(onClick = onReset) {
                Text(
                    text = "${(zoom * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center
                )
            }
            IconButton(
                onClick = onZoomIn,
                enabled = zoom < MAX_ZOOM
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = stringResource(R.string.action_zoom_in)
                )
            }
        }
    }
}

private fun Modifier.pinchToZoom(
    onZoom: suspend (Float, Offset, Offset) -> Unit
): Modifier = pointerInput(Unit) {
    val gestureScope = CoroutineScope(currentCoroutineContext())
    val zoomMutex = Mutex()
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var totalZoom = 1f
        var pastTouchSlop = false
        do {
            val event = awaitPointerEvent()
            if (event.changes.count { it.pressed } < 2) continue
            val zoomChange = event.calculateZoom()
            val previousCentroid = event.calculateCentroid(useCurrent = false)
            val centroid = event.calculateCentroid()
            totalZoom *= zoomChange
            if (!pastTouchSlop) {
                val zoomMotion = abs(1f - totalZoom) *
                    event.calculateCentroidSize(useCurrent = false)
                pastTouchSlop = zoomMotion > viewConfiguration.touchSlop
            }
            if (pastTouchSlop && zoomChange != 1f) {
                gestureScope.launch {
                    zoomMutex.withLock {
                        onZoom(zoomChange, previousCentroid, centroid)
                    }
                }
                event.changes.forEach { change ->
                    if (change.pressed) change.consume()
                }
            }
        } while (event.changes.any { it.pressed })
    }
}

private fun renderPdf(file: File, scale: Float): List<Bitmap> {
    val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    try {
        val renderer = PdfRenderer(descriptor)
        try {
            val result = ArrayList<Bitmap>(renderer.pageCount)
            for (index in 0 until renderer.pageCount) {
                val page = renderer.openPage(index)
                try {
                    val bitmap = Bitmap.createBitmap(
                        (page.width * scale).toInt(),
                        (page.height * scale).toInt(),
                        Bitmap.Config.ARGB_8888
                    )
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    result += bitmap
                } finally {
                    page.close()
                }
            }
            return result
        } finally {
            renderer.close()
        }
    } finally {
        descriptor.close()
    }
}
