package com.kotoma.app.ui.screens

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.Coil
import coil.compose.SubcomposeAsyncImage
import com.kotoma.app.data.ChapterContent
import com.kotoma.app.data.ChapterProgress
import com.kotoma.app.data.LocalStorage
import com.kotoma.app.data.Series
import com.kotoma.app.data.SettingsData
import com.kotoma.app.data.SourceChapter
import com.kotoma.app.sources.SourceClient
import com.kotoma.app.ui.components.FlatMetaChip
import com.kotoma.app.ui.components.HairlineDivider
import com.kotoma.app.ui.components.SegmentedPill
import com.kotoma.app.ui.theme.NovelCanvasThemes
import com.kotoma.app.ui.theme.KotomaTheme
import com.kotoma.app.ui.theme.novelCanvasById
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun ReaderScreen(
    storage: LocalStorage,
    series: Series,
    initialChapter: SourceChapter,
    chapterList: List<SourceChapter>,
    settings: SettingsData,
    initialProgress: ChapterProgress?,
    onBack: () -> Unit,
    onProgressChange: (Series, SourceChapter, Int, Int, Float, Boolean) -> Unit,
    onUpdateSettings: (SettingsData) -> Unit
) {
    val p = KotomaTheme.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentChapter by remember(initialChapter.id) { mutableStateOf(initialChapter) }
    var content by remember { mutableStateOf<ChapterContent?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var hudVisible by remember { mutableStateOf(true) }
    var showSettingsPanel by remember { mutableStateOf(false) }

    var mangaMode by remember {
        mutableStateOf(series.readerOverride?.mode ?: settings.defaultMangaMode)
    }
    var novelFontSize by remember {
        mutableIntStateOf(series.readerOverride?.fontSize ?: settings.novelFontSize)
    }
    var novelLineHeight by remember {
        mutableFloatStateOf(series.readerOverride?.lineHeight ?: settings.novelLineHeight)
    }
    var novelThemeId by remember {
        mutableStateOf(series.readerOverride?.novelTheme ?: settings.novelCanvasTheme)
    }
    var novelFontFamilyId by remember {
        mutableStateOf(series.readerOverride?.fontFamily ?: settings.novelFontFamily)
    }
    val novelComposeFont = when (novelFontFamilyId) {
        "sans" -> FontFamily.SansSerif
        "mono" -> FontFamily.Monospace
        else -> FontFamily.Serif
    }

    val chapterIndex = remember(currentChapter.id, chapterList) {
        chapterList.indexOfFirst { it.id == currentChapter.id }
    }
    val prevChapter = if (chapterIndex > 0) chapterList[chapterIndex - 1] else null
    val nextChapter = if (chapterIndex in 0 until chapterList.lastIndex) chapterList[chapterIndex + 1] else null

    var currentPage by remember(currentChapter.id) {
        mutableIntStateOf(if (currentChapter.id == initialChapter.id) initialProgress?.currentPage ?: 0 else 0)
    }
    var totalPages by remember(currentChapter.id) { mutableIntStateOf(0) }
    var scrollPercent by remember(currentChapter.id) {
        mutableFloatStateOf(if (currentChapter.id == initialChapter.id) initialProgress?.scrollPercent ?: 0f else 0f)
    }

    // TTS state for Light Novels
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var ttsSpeaking by remember { mutableStateOf(false) }
    var ttsRate by remember { mutableFloatStateOf(1.0f) }
    var ttsActiveIndex by remember { mutableIntStateOf(-1) }

    val novelParagraphs = remember(content?.htmlContent) {
        val raw = content?.htmlContent.orEmpty()
        if (raw.isBlank()) {
            emptyList()
        } else {
            val out = mutableListOf<String>()
            for (part in raw.split(Regex("\n\\s*\n|\n"))) {
                val trimmed = part.trim()
                if (trimmed.isEmpty()) continue
                if (trimmed.length <= 1000) {
                    out.add(trimmed)
                } else {
                    var i = 0
                    while (i < trimmed.length) {
                        val end = (i + 950).coerceAtMost(trimmed.length)
                        out.add(trimmed.substring(i, end).trim())
                        i = end
                    }
                }
            }
            out
        }
    }

    val novelReadingMinutes = remember(novelParagraphs) {
        if (novelParagraphs.isEmpty()) 0
        else {
            val words = novelParagraphs.sumOf { it.split(Regex("\\s+")).size }
            (words / 230).coerceAtLeast(1)
        }
    }

    DisposableEffect(series.mediaType) {
        if (series.mediaType == "novel") {
            var engine: TextToSpeech? = null
            runCatching {
                engine = TextToSpeech(context) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        runCatching {
                            val lang = if (series.sourceId == "syosetu") Locale.JAPANESE else Locale.US
                            val res = engine?.setLanguage(lang)
                            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                                engine?.language = Locale.getDefault()
                            }
                            ttsReady = true
                        }
                    }
                }
            }
            ttsEngine = engine
        }
        onDispose {
            runCatching {
                ttsEngine?.stop()
                ttsEngine?.shutdown()
            }
            ttsEngine = null
            ttsReady = false
            ttsSpeaking = false
        }
    }

    fun speakFrom(startIdx: Int) {
        val tts = ttsEngine ?: return
        if (!ttsReady || novelParagraphs.isEmpty()) return
        val safeIdx = startIdx.coerceIn(0, novelParagraphs.lastIndex)
        runCatching {
            tts.setSpeechRate(ttsRate)
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    val idx = utteranceId?.removePrefix("p_")?.toIntOrNull() ?: return
                    scope.launch { ttsActiveIndex = idx }
                }

                override fun onDone(utteranceId: String?) {
                    val idx = utteranceId?.removePrefix("p_")?.toIntOrNull() ?: return
                    scope.launch {
                        if (idx >= novelParagraphs.lastIndex) {
                            ttsSpeaking = false
                            ttsActiveIndex = -1
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    scope.launch { ttsSpeaking = false }
                }
            })
            tts.stop()
            val window = novelParagraphs.drop(safeIdx).take(30)
            window.forEachIndexed { offset, para ->
                val clipped = para.take(2800)
                val queueMode = if (offset == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                tts.speak(clipped, queueMode, null, "p_${safeIdx + offset}")
            }
            ttsActiveIndex = safeIdx
            ttsSpeaking = true
        }.onFailure {
            ttsSpeaking = false
        }
    }

    fun stopTts() {
        runCatching { ttsEngine?.stop() }
        ttsSpeaking = false
        ttsActiveIndex = -1
    }

    BackHandler {
        stopTts()
        onBack()
    }

    fun loadChapter(ch: SourceChapter) {
        stopTts()
        scope.launch {
            isLoading = true
            errorMsg = null
            content = null

            val offline = storage.loadOfflineChapterContent(series.id, ch.id)
            if (offline != null) {
                content = offline
                totalPages = offline.pages.size
                isLoading = false
                return@launch
            }

            SourceClient.getChapterContent(series.sourceId, ch.id, settings.dataSaver)
                .onSuccess { res ->
                    content = res
                    totalPages = res.pages.size
                    if (res.mediaType == "manga" && res.pages.isEmpty()) {
                        errorMsg = "No pages returned for this chapter."
                    }
                }
                .onFailure { err ->
                    errorMsg = err.message ?: "Failed to load chapter content."
                }
            isLoading = false
        }
    }

    LaunchedEffect(currentChapter.id) {
        loadChapter(currentChapter)
    }

    val canvasColors = novelCanvasById(novelThemeId)
    val readerBg = if (series.mediaType == "novel") canvasColors.background else Color.Black

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(readerBg)
    ) {
        when {
            isLoading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = p.accent, strokeWidth = 2.dp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Loading ${currentChapter.title.ifBlank { "Chapter ${currentChapter.number}" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (series.mediaType == "novel") canvasColors.muted else Color(0xFFB0B4BC)
                        )
                    }
                }
            }

            errorMsg != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = p.danger
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextButton(onClick = { loadChapter(currentChapter) }) {
                            Text("Retry", color = p.accent)
                        }
                        TextButton(onClick = onBack) {
                            Text("Go Back", color = p.inkMuted)
                        }
                    }
                }
            }

            content?.mediaType == "manga" -> {
                val pages = content?.pages.orEmpty()
                val referer = SourceClient.refererForSource(series.sourceId)

                if (mangaMode == "webtoon") {
                    val listState = rememberLazyListState(
                        initialFirstVisibleItemIndex = currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                    )
                    val firstVisible by remember { derivedStateOf { listState.firstVisibleItemIndex } }
                    LaunchedEffect(firstVisible, pages.size) {
                        if (pages.isNotEmpty()) {
                            currentPage = firstVisible
                            delay(280)
                            val completed = firstVisible >= pages.lastIndex
                            onProgressChange(
                                series,
                                currentChapter,
                                firstVisible,
                                pages.size,
                                (firstVisible + 1).toFloat() / pages.size.toFloat(),
                                completed
                            )
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                hudVisible = !hudVisible
                                if (!hudVisible) showSettingsPanel = false
                            }
                    ) {
                        itemsIndexed(pages, key = { idx, _ -> "${currentChapter.id}_$idx" }) { idx, url ->
                            var retryNonce by remember(url) { mutableIntStateOf(0) }
                            SubcomposeAsyncImage(
                                model = remember(url, referer, settings.dataSaver, retryNonce) {
                                    SourceClient.buildImageRequest(
                                        context,
                                        url,
                                        referer = referer,
                                        sourceId = series.sourceId,
                                        dataSaver = settings.dataSaver,
                                        maxWidth = 900,
                                        maxHeight = 1440
                                    )
                                },
                                contentDescription = "Page ${idx + 1}",
                                contentScale = ContentScale.FillWidth,
                                loading = {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(320.dp)
                                            .background(Color(0xFF101217)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = p.accent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                },
                                error = {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(180.dp)
                                            .background(Color(0xFF14171F))
                                            .clickable { retryNonce += 1 },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = "Page ${idx + 1} failed to load",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFB0B4BC)
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = "Tap to retry",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = p.accent
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.Black)
                            )
                        }
                    }
                } else {
                    val isRtl = mangaMode == "paged-rtl"
                    val pagerState = rememberPagerState(
                        initialPage = currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0)),
                        pageCount = { pages.size }
                    )

                    LaunchedEffect(pagerState.currentPage, pages.size, settings.dataSaver) {
                        if (pages.isNotEmpty()) {
                            currentPage = pagerState.currentPage
                            // Preload next 3 pages in background for instant turning
                            val loader = Coil.imageLoader(context)
                            for (nextIdx in (pagerState.currentPage + 1)..minOf(pages.lastIndex, pagerState.currentPage + 3)) {
                                loader.enqueue(
                                    SourceClient.buildImageRequest(
                                        context,
                                        pages[nextIdx],
                                        referer = referer,
                                        sourceId = series.sourceId,
                                        dataSaver = settings.dataSaver,
                                        maxWidth = 960,
                                        maxHeight = 1440
                                    )
                                )
                            }
                            delay(250)
                            val completed = pagerState.currentPage >= pages.lastIndex
                            onProgressChange(
                                series,
                                currentChapter,
                                pagerState.currentPage,
                                pages.size,
                                (pagerState.currentPage + 1).toFloat() / pages.size.toFloat(),
                                completed
                            )
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        reverseLayout = isRtl,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(isRtl, pages.size) {
                                detectTapGestures { offset ->
                                    val w = size.width
                                    when {
                                        offset.x < w * 0.28f -> {
                                            scope.launch {
                                                val target = if (isRtl) pagerState.currentPage + 1 else pagerState.currentPage - 1
                                                if (target in pages.indices) pagerState.animateScrollToPage(target)
                                            }
                                        }
                                        offset.x > w * 0.72f -> {
                                            scope.launch {
                                                val target = if (isRtl) pagerState.currentPage - 1 else pagerState.currentPage + 1
                                                if (target in pages.indices) pagerState.animateScrollToPage(target)
                                            }
                                        }
                                        else -> {
                                            hudVisible = !hudVisible
                                            if (!hudVisible) showSettingsPanel = false
                                        }
                                    }
                                }
                            }
                    ) { pageIdx ->
                        var retryNonce by remember(pages[pageIdx]) { mutableIntStateOf(0) }
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            SubcomposeAsyncImage(
                                model = remember(pages[pageIdx], referer, settings.dataSaver, retryNonce) {
                                    SourceClient.buildImageRequest(
                                        context,
                                        pages[pageIdx],
                                        referer = referer,
                                        sourceId = series.sourceId,
                                        dataSaver = settings.dataSaver,
                                        maxWidth = 960,
                                        maxHeight = 1440
                                    )
                                },
                                contentDescription = "Page ${pageIdx + 1}",
                                contentScale = ContentScale.Fit,
                                loading = {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = p.accent, strokeWidth = 2.dp)
                                    }
                                },
                                error = {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clickable { retryNonce += 1 },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = "Page ${pageIdx + 1} failed to load",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFB0B4BC)
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = "Tap to retry",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = p.accent
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            content?.mediaType == "novel" -> {
                val listState = rememberLazyListState()
                val visibleIdx by remember { derivedStateOf { listState.firstVisibleItemIndex } }

                LaunchedEffect(visibleIdx, novelParagraphs.size) {
                    if (novelParagraphs.isNotEmpty()) {
                        val pct = (visibleIdx + 1).toFloat() / novelParagraphs.size.toFloat()
                        scrollPercent = pct.coerceIn(0f, 1f)
                        delay(350)
                        onProgressChange(
                            series,
                            currentChapter,
                            visibleIdx,
                            novelParagraphs.size,
                            scrollPercent,
                            scrollPercent >= 0.92f
                        )
                    }
                }

                LaunchedEffect(ttsActiveIndex) {
                    if (ttsActiveIndex in novelParagraphs.indices) {
                        listState.animateScrollToItem(ttsActiveIndex)
                    }
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            hudVisible = !hudVisible
                            if (!hudVisible) showSettingsPanel = false
                        }
                ) {
                    item {
                        Column(modifier = Modifier.padding(bottom = 12.dp)) {
                            Text(
                                text = currentChapter.title.ifBlank { "Chapter ${currentChapter.number}" },
                                fontFamily = novelComposeFont,
                                fontSize = (novelFontSize + 6).sp,
                                lineHeight = (novelFontSize + 12).sp,
                                fontWeight = FontWeight.SemiBold,
                                color = canvasColors.ink
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "${series.title}${if (novelReadingMinutes > 0) " / Est. $novelReadingMinutes min" else ""}${if (content?.isOffline == true) " / Offline" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = canvasColors.muted
                            )
                            Spacer(Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(canvasColors.hairline)
                            )
                        }
                    }

                    itemsIndexed(novelParagraphs) { idx, para ->
                        val active = idx == ttsActiveIndex
                        Text(
                            text = para,
                            fontFamily = novelComposeFont,
                            fontSize = novelFontSize.sp,
                            lineHeight = (novelFontSize * novelLineHeight).sp,
                            color = canvasColors.ink,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (active) canvasColors.highlight else Color.Transparent)
                                .padding(vertical = if (active) 4.dp else 0.dp, horizontal = if (active) 6.dp else 0.dp)
                        )
                    }

                    item {
                        Spacer(Modifier.height(24.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                enabled = prevChapter != null,
                                onClick = { prevChapter?.let { currentChapter = it } }
                            ) {
                                Text("Previous", color = if (prevChapter != null) canvasColors.ink else canvasColors.muted)
                            }
                            TextButton(
                                enabled = nextChapter != null,
                                onClick = {
                                    onProgressChange(series, currentChapter, novelParagraphs.size, novelParagraphs.size, 1f, true)
                                    nextChapter?.let { currentChapter = it }
                                }
                            ) {
                                Text("Next Chapter", color = if (nextChapter != null) p.accent else canvasColors.muted)
                            }
                        }
                    }
                }
            }
        }

        // Top HUD
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.surface.copy(alpha = 0.94f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        stopTts()
                        onBack()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = p.ink
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = series.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = p.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${currentChapter.title.ifBlank { "Chapter ${currentChapter.number}" }}${if (content?.isOffline == true) " / Offline" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = {
                        onProgressChange(
                            series,
                            currentChapter,
                            currentPage,
                            totalPages.coerceAtLeast(1),
                            1f,
                            true
                        )
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Mark read",
                            tint = p.ok
                        )
                    }
                    IconButton(onClick = { showSettingsPanel = !showSettingsPanel }) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Reader settings",
                            tint = if (showSettingsPanel) p.accent else p.ink
                        )
                    }
                }
                HairlineDivider()
            }
        }

        // Bottom HUD + Settings Panel
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.surface.copy(alpha = 0.95f))
            ) {
                HairlineDivider()

                if (showSettingsPanel) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (series.mediaType == "manga") {
                            Text(
                                text = "Reading Mode",
                                style = MaterialTheme.typography.labelMedium,
                                color = p.inkMuted
                            )
                            val modes = listOf("paged-rtl", "paged-ltr", "webtoon")
                            val modeLabels = listOf("Paged RTL", "Paged LTR", "Webtoon")
                            val selIdx = modes.indexOf(mangaMode).coerceAtLeast(0)
                            SegmentedPill(
                                options = modeLabels,
                                selectedIndex = selIdx,
                                onSelect = { idx ->
                                    val chosen = modes[idx]
                                    mangaMode = chosen
                                    onUpdateSettings(settings.copy(defaultMangaMode = chosen))
                                }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Data Saver (smaller pages)", style = MaterialTheme.typography.labelMedium, color = p.inkMuted)
                                Switch(
                                    checked = settings.dataSaver,
                                    onCheckedChange = { onUpdateSettings(settings.copy(dataSaver = it)) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = p.accent)
                                )
                            }
                        } else {
                            Text(
                                text = "Font Family",
                                style = MaterialTheme.typography.labelMedium,
                                color = p.inkMuted
                            )
                            val fontIds = listOf("serif", "sans", "mono")
                            val fontLabels = listOf("Serif", "Sans", "Mono")
                            SegmentedPill(
                                options = fontLabels,
                                selectedIndex = fontIds.indexOf(novelFontFamilyId).coerceAtLeast(0),
                                onSelect = { idx ->
                                    val chosen = fontIds[idx]
                                    novelFontFamilyId = chosen
                                    onUpdateSettings(settings.copy(novelFontFamily = chosen))
                                }
                            )
                            Text(
                                text = "Canvas Theme",
                                style = MaterialTheme.typography.labelMedium,
                                color = p.inkMuted
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                NovelCanvasThemes.forEach { t ->
                                    FlatMetaChip(
                                        label = t.label,
                                        selected = novelThemeId == t.id,
                                        onClick = {
                                            novelThemeId = t.id
                                            onUpdateSettings(settings.copy(novelCanvasTheme = t.id))
                                        }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Font Size", style = MaterialTheme.typography.labelMedium, color = p.inkMuted)
                                Text("${novelFontSize}sp", style = MaterialTheme.typography.labelMedium, color = p.ink)
                            }
                            Slider(
                                value = novelFontSize.toFloat(),
                                onValueChange = { novelFontSize = it.toInt() },
                                onValueChangeFinished = {
                                    onUpdateSettings(settings.copy(novelFontSize = novelFontSize))
                                },
                                valueRange = 14f..28f,
                                colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Line Height", style = MaterialTheme.typography.labelMedium, color = p.inkMuted)
                                Text(String.format(Locale.US, "%.2fx", novelLineHeight), style = MaterialTheme.typography.labelMedium, color = p.ink)
                            }
                            Slider(
                                value = novelLineHeight,
                                onValueChange = { novelLineHeight = it },
                                onValueChangeFinished = {
                                    onUpdateSettings(settings.copy(novelLineHeight = novelLineHeight))
                                },
                                valueRange = 1.3f..2.2f,
                                colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent)
                            )
                        }
                    }
                    HairlineDivider()
                }

                // Controls strip
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (series.mediaType == "novel") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (ttsSpeaking) p.accentSoft else p.elevated)
                                        .border(1.dp, if (ttsSpeaking) p.accent else p.hairline, RoundedCornerShape(6.dp))
                                        .clickable {
                                            if (ttsSpeaking) {
                                                stopTts()
                                            } else {
                                                speakFrom(if (ttsActiveIndex >= 0) ttsActiveIndex else 0)
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (ttsSpeaking) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                            contentDescription = "TTS Play/Pause",
                                            tint = if (ttsSpeaking) p.accent else p.ink,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (ttsSpeaking) "Pause TTS" else "Read Aloud",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = p.ink
                                        )
                                    }
                                }
                                if (ttsSpeaking) {
                                    IconButton(onClick = { stopTts() }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Outlined.Stop, contentDescription = "Stop TTS", tint = p.inkMuted, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(0.8f, 1.0f, 1.25f, 1.5f).forEach { rate ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (ttsRate == rate) p.accent else p.elevated)
                                            .clickable {
                                                ttsRate = rate
                                                ttsEngine?.setSpeechRate(rate)
                                            }
                                            .padding(horizontal = 7.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "${rate}x",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (ttsRate == rate) p.onAccent else p.inkMuted
                                        )
                                    }
                                }
                            }
                        }
                    } else if (totalPages > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${currentPage + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = p.ink,
                                modifier = Modifier.width(26.dp)
                            )
                            Slider(
                                value = currentPage.toFloat().coerceIn(0f, (totalPages - 1).toFloat()),
                                onValueChange = { currentPage = it.toInt() },
                                valueRange = 0f..(totalPages - 1).toFloat(),
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = p.accent,
                                    activeTrackColor = p.accent,
                                    inactiveTrackColor = p.hairline
                                )
                            )
                            Text(
                                text = "$totalPages",
                                style = MaterialTheme.typography.labelSmall,
                                color = p.inkMuted,
                                modifier = Modifier.width(26.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = prevChapter != null) {
                                    prevChapter?.let { currentChapter = it }
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Previous chapter",
                                tint = if (prevChapter != null) p.ink else p.inkSubtle,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Prev Ch.",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (prevChapter != null) p.ink else p.inkSubtle
                            )
                        }

                        Text(
                            text = if (series.mediaType == "novel") {
                                "${(scrollPercent * 100).toInt()}%"
                            } else {
                                if (totalPages > 0) "${currentPage + 1} / $totalPages" else "Manga"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = p.inkMuted
                        )

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = nextChapter != null) {
                                    nextChapter?.let { currentChapter = it }
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Next Ch.",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (nextChapter != null) p.ink else p.inkSubtle
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                contentDescription = "Next chapter",
                                tint = if (nextChapter != null) p.ink else p.inkSubtle,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
