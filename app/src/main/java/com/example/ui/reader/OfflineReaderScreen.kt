package com.example.ui.reader

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import com.example.R
import com.example.data.local.LocalComicEntity
import com.example.data.reader.ComicPageSource
import com.example.data.reader.ComicReaderSession
import com.example.data.reader.ImageCropUtil
import com.example.data.reader.ReaderImagePipeline
import com.example.data.reader.ReaderSpread
import com.example.data.reader.ReaderZoomSpec
import com.example.data.reader.SpreadLayoutPlanner
import com.example.ui.theme.Blue500
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Surface700
import com.example.ui.theme.Surface800
import com.example.ui.theme.Surface900
import com.example.ui.theme.Surface950
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc800
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OfflineReaderScreen(
  session: ComicReaderSession,
  keepScreenOn: Boolean,
  volumeKeyNavEnabled: Boolean,
  autoCropBorders: Boolean,
  dualPageInLandscape: Boolean,
  offsetCoverPage: Boolean,
  volumeKeySteps: SharedFlow<Int>,
  onToggleKeepScreenOn: (Boolean) -> Unit,
  onToggleVolumeKeyNav: (Boolean) -> Unit,
  onToggleAutoCropBorders: (Boolean) -> Unit,
  onToggleDualPageInLandscape: (Boolean) -> Unit,
  onToggleOffsetCoverPage: (Boolean) -> Unit,
  onProgressChanged: (page: Int, totalPages: Int, readingMode: String) -> Unit,
  onTranslateInKomaTl: (LocalComicEntity) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val pageCount = session.pageCount.coerceAtLeast(1)

  var readingMode by remember(session.comic.id) {
    mutableStateOf(session.comic.readingMode.ifBlank { "WEBTOON" })
  }
  var currentPage by remember(session.comic.id) {
    mutableIntStateOf(session.comic.currentPage.coerceIn(0, pageCount - 1))
  }
  var hudVisible by remember { mutableStateOf(true) }
  var settingsPanelVisible by remember { mutableStateOf(false) }
  var autoScrollActive by remember { mutableStateOf(false) }
  var autoScrollSpeed by remember { mutableFloatStateOf(4f) }
  var brightnessOverride by remember { mutableFloatStateOf(-1f) } // -1 = system default

  var zoomScale by remember(session.comic.id) { mutableFloatStateOf(ReaderZoomSpec.MIN_ZOOM) }
  var panOffset by remember(session.comic.id) { mutableStateOf(Offset.Zero) }
  var viewportSize by remember { mutableStateOf(IntSize.Zero) }
  var zoomAnimationJob by remember { mutableStateOf<Job?>(null) }

  var widePageIndices by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }
  var hasScannedWidePages by remember(session) { mutableStateOf(false) }

  val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentPage)

  fun cancelZoomAnimation() {
    zoomAnimationJob?.cancel()
    zoomAnimationJob = null
  }

  fun clampPanForScale(offset: Offset, scale: Float, container: IntSize): Offset {
    if (scale <= ReaderZoomSpec.ZOOMED_THRESHOLD) return Offset.Zero
    val maxPanX = ((container.width * (scale - 1f)) / 2f).coerceAtLeast(0f)
    val maxPanY = ((container.height * (scale - 1f)) / 2f).coerceAtLeast(0f)
    return Offset(
      x = offset.x.coerceIn(-maxPanX, maxPanX),
      y = offset.y.coerceIn(-maxPanY, maxPanY),
    )
  }

  fun resetZoomImmediate() {
    cancelZoomAnimation()
    zoomScale = ReaderZoomSpec.MIN_ZOOM
    panOffset = Offset.Zero
  }

  fun animateZoomTo(targetScale: Float, targetOffset: Offset = Offset.Zero) {
    cancelZoomAnimation()
    val clampedScale = targetScale.coerceIn(ReaderZoomSpec.MIN_ZOOM, ReaderZoomSpec.MAX_ZOOM)
    val startScale = zoomScale
    val startOffset = panOffset
    val endOffset = if (clampedScale <= ReaderZoomSpec.ZOOMED_THRESHOLD) {
      Offset.Zero
    } else {
      clampPanForScale(targetOffset, clampedScale, viewportSize)
    }
    zoomAnimationJob = scope.launch {
      animate(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = tween(durationMillis = 180),
      ) { progress, _ ->
        zoomScale = startScale + (clampedScale - startScale) * progress
        panOffset = Offset(
          x = startOffset.x + (endOffset.x - startOffset.x) * progress,
          y = startOffset.y + (endOffset.y - startOffset.y) * progress,
        )
      }
      zoomScale = clampedScale
      panOffset = endOffset
    }
  }

  fun handleDoubleTapZoom(tapOffset: Offset, container: IntSize, isWebtoon: Boolean) {
    val nextScale = ReaderZoomSpec.nextDoubleTapScale(zoomScale)
    if (nextScale <= ReaderZoomSpec.ZOOMED_THRESHOLD) {
      animateZoomTo(ReaderZoomSpec.MIN_ZOOM, Offset.Zero)
      return
    }
    val center = Offset(container.width / 2f, container.height / 2f)
    val scaleFactor = nextScale / zoomScale.coerceAtLeast(ReaderZoomSpec.MIN_ZOOM)
    val focalFromCenter = tapOffset - center
    val rawOffset = (panOffset - focalFromCenter) * scaleFactor + focalFromCenter
    val targetOffset = if (isWebtoon) {
      Offset(x = rawOffset.x, y = 0f)
    } else {
      rawOffset
    }
    animateZoomTo(nextScale, targetOffset)
  }

  fun stepZoomHud(targetScale: Float) {
    val clamped = targetScale.coerceIn(ReaderZoomSpec.MIN_ZOOM, ReaderZoomSpec.MAX_ZOOM)
    if (clamped <= ReaderZoomSpec.ZOOMED_THRESHOLD) {
      animateZoomTo(ReaderZoomSpec.MIN_ZOOM, Offset.Zero)
    } else {
      val ratio = clamped / zoomScale.coerceAtLeast(ReaderZoomSpec.MIN_ZOOM)
      val adjustedOffset = Offset(panOffset.x * ratio, panOffset.y * ratio)
      animateZoomTo(clamped, adjustedOffset)
    }
  }

  BackHandler { onClose() }

  // Release ZipFile / PdfRenderer handles and high-res LRU bitmaps cleanly when exiting the Offline Reader
  DisposableEffect(session) {
    onDispose {
      session.close()
      ReaderImagePipeline.clearMemoryCache()
    }
  }

  // Gently prefetch adjacent ZipFile pages so swiping large CBZ volumes stays instant
  LaunchedEffect(session, currentPage) {
    val nextSource = session.pages.getOrNull(currentPage + 1) as? ComicPageSource.ZipEntryPage
    if (nextSource != null) {
      session.prefetchZipPage(nextSource.pageIndex, nextSource.entryName)
    }
    val prevSource = session.pages.getOrNull(currentPage - 1) as? ComicPageSource.ZipEntryPage
    if (prevSource != null) {
      session.prefetchZipPage(prevSource.pageIndex, prevSource.entryName)
    }
  }

  // Keep Screen On & Window Brightness Override lifecycle
  DisposableEffect(keepScreenOn, brightnessOverride) {
    val window = (context as? Activity)?.window
    if (window != null) {
      if (keepScreenOn) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      }
      val lp = window.attributes
      lp.screenBrightness = if (brightnessOverride < 0f) {
        WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
      } else {
        brightnessOverride.coerceIn(0.05f, 1f)
      }
      window.attributes = lp
    }
    onDispose {
      val w = (context as? Activity)?.window ?: return@onDispose
      w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      val lp = w.attributes
      lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
      w.attributes = lp
    }
  }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .background(Surface950)
      .onSizeChanged { viewportSize = it },
  ) {
    val isLandscape = maxWidth > maxHeight
    val dualPageActive = readingMode != "WEBTOON" && isLandscape && dualPageInLandscape

    // Lazily detect wide double-page spreads (width > height * 1.15f) with zero pixel allocation
    LaunchedEffect(session, dualPageActive) {
      if (!dualPageActive || hasScannedWidePages) return@LaunchedEffect
      val detected = withContext(Dispatchers.IO) {
        val found = LinkedHashSet<Int>()
        session.pages.forEachIndexed { idx, source ->
          val ratio = ImageCropUtil.readPageAspectRatio(context, session, source)
          if (SpreadLayoutPlanner.isWideSpread(ratio)) {
            found.add(idx)
          }
        }
        found.toSet()
      }
      widePageIndices = detected
      hasScannedWidePages = true
    }

    val safeSpreads = remember(pageCount, dualPageActive, widePageIndices, offsetCoverPage) {
      val built = SpreadLayoutPlanner.buildSpreads(
        pageCount = pageCount,
        dualPageEnabled = dualPageActive,
        widePageIndices = widePageIndices,
        offsetCoverPage = offsetCoverPage,
      )
      if (built.isNotEmpty()) built else listOf(ReaderSpread.Single(0))
    }

    val pagerState = rememberPagerState(
      initialPage = SpreadLayoutPlanner.spreadIndexForPage(safeSpreads, currentPage),
      pageCount = { safeSpreads.size },
    )

    // Keep track of which spread layout list has been synchronized into pagerState
    var syncedSpreads by remember(session.comic.id) { mutableStateOf(safeSpreads) }

    // Track visible page in Webtoon mode
    val webtoonCurrentPage by remember {
      derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, pageCount - 1) }
    }

    LaunchedEffect(webtoonCurrentPage, readingMode) {
      if (readingMode == "WEBTOON") {
        currentPage = webtoonCurrentPage
        onProgressChanged(currentPage, pageCount, readingMode)
      }
    }

    // Re-anchor pager when spreads change (orientation change, wide spreads detected, dual/cover toggles)
    LaunchedEffect(safeSpreads, readingMode) {
      if (readingMode != "WEBTOON") {
        val targetSpread = SpreadLayoutPlanner.spreadIndexForPage(safeSpreads, currentPage)
          .coerceIn(0, (safeSpreads.size - 1).coerceAtLeast(0))
        if (pagerState.currentPage != targetSpread) {
          pagerState.scrollToPage(targetSpread)
        }
      }
      syncedSpreads = safeSpreads
    }

    // Track user swipes in Paged mode without letting transient spread rebuilds overwrite currentPage
    LaunchedEffect(pagerState.currentPage, readingMode, syncedSpreads) {
      if (readingMode != "WEBTOON" && syncedSpreads === safeSpreads) {
        val spread = safeSpreads.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
        if (currentPage !in spread.pageIndices) {
          currentPage = spread.primaryPageIndex.coerceIn(0, pageCount - 1)
        }
        onProgressChanged(currentPage, pageCount, readingMode)
      }
    }

    // Reset zoom cleanly to 1.0x when changing pages in Paged mode (RTL / LTR)
    LaunchedEffect(pagerState.currentPage, readingMode) {
      if (readingMode != "WEBTOON") {
        resetZoomImmediate()
      }
    }

    // Sync position and reset zoom cleanly when switching reading modes
    LaunchedEffect(readingMode) {
      autoScrollActive = false
      resetZoomImmediate()
      if (readingMode == "WEBTOON") {
        listState.scrollToItem(currentPage)
      } else {
        val targetSpread = SpreadLayoutPlanner.spreadIndexForPage(safeSpreads, currentPage)
          .coerceIn(0, (safeSpreads.size - 1).coerceAtLeast(0))
        pagerState.scrollToPage(targetSpread)
      }
      onProgressChanged(currentPage, pageCount, readingMode)
    }

    // Hands-free Manhwa Auto-Scroll loop
    LaunchedEffect(autoScrollActive, autoScrollSpeed, readingMode) {
      if (!autoScrollActive || readingMode != "WEBTOON") return@LaunchedEffect
      while (autoScrollActive) {
        val consumed = listState.scrollBy(autoScrollSpeed * 2.5f)
        if (consumed == 0f) {
          autoScrollActive = false
          break
        }
        delay(16L)
      }
    }

    fun jumpToPage(target: Int) {
      val clamped = target.coerceIn(0, pageCount - 1)
      currentPage = clamped
      scope.launch {
        if (readingMode == "WEBTOON") {
          listState.scrollToItem(clamped)
        } else {
          val targetSpread = SpreadLayoutPlanner.spreadIndexForPage(safeSpreads, clamped)
            .coerceIn(0, (safeSpreads.size - 1).coerceAtLeast(0))
          pagerState.animateScrollToPage(targetSpread)
        }
      }
    }

    fun stepSpread(delta: Int) {
      if (readingMode == "WEBTOON") {
        jumpToPage(currentPage + delta)
      } else {
        val targetSpread = (pagerState.currentPage + delta)
          .coerceIn(0, (safeSpreads.size - 1).coerceAtLeast(0))
        val spread = safeSpreads.getOrNull(targetSpread) ?: return
        currentPage = spread.primaryPageIndex.coerceIn(0, pageCount - 1)
        scope.launch {
          pagerState.animateScrollToPage(targetSpread)
        }
      }
    }

    // Volume key page turning
    LaunchedEffect(volumeKeySteps, readingMode, safeSpreads) {
      volumeKeySteps.collect { delta ->
        stepSpread(delta)
      }
    }

    val activeSpread = if (readingMode != "WEBTOON") {
      safeSpreads.getOrNull(pagerState.currentPage)
    } else {
      null
    }

    val isZoomed = zoomScale > ReaderZoomSpec.ZOOMED_THRESHOLD
    val liveScale by rememberUpdatedState(zoomScale)
    val liveOffset by rememberUpdatedState(panOffset)

    if (readingMode == "WEBTOON") {
      // Gapless vertical long-strip Webtoon mode with full 1.0x-4.0x pinch, double-tap, and conflict-free pan/scroll
      Box(
        modifier = Modifier
          .fillMaxSize()
          .pointerInput(session.comic.id) {
            awaitEachGesture {
              awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
              var pastTouchSlop = false
              var totalPan = Offset.Zero
              val touchSlop = viewConfiguration.touchSlop
              var didTransform = false

              do {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val pressedCount = event.changes.count { it.pressed }
                val currentScale = liveScale

                if (pressedCount >= 2) {
                  pastTouchSlop = true
                  didTransform = true
                  cancelZoomAnimation()
                  val zoomChange = event.calculateZoom()
                  val panChange = event.calculatePan()
                  val centroid = event.calculateCentroid(useCurrent = false)
                  val nextScale = (currentScale * zoomChange).coerceIn(
                    ReaderZoomSpec.MIN_ZOOM,
                    ReaderZoomSpec.MAX_ZOOM,
                  )
                  val scaleFactor = nextScale / currentScale.coerceAtLeast(ReaderZoomSpec.MIN_ZOOM)
                  val centerX = size.width / 2f
                  val focalX = if (centroid != Offset.Unspecified) centroid.x - centerX else 0f
                  val rawX = (liveOffset.x - focalX) * scaleFactor + focalX + panChange.x
                  val maxPanX = ((size.width * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                  val maxPanY = ((size.height * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                  zoomScale = nextScale
                  panOffset = if (nextScale > ReaderZoomSpec.ZOOMED_THRESHOLD) {
                    Offset(
                      x = rawX.coerceIn(-maxPanX, maxPanX),
                      y = liveOffset.y.coerceIn(-maxPanY, maxPanY),
                    )
                  } else {
                    Offset.Zero
                  }
                  if (panChange.y != 0f) {
                    listState.dispatchRawDelta(-panChange.y / nextScale)
                  }
                  event.changes.forEach { if (it.pressed) it.consume() }
                } else if (pressedCount == 1 && currentScale > ReaderZoomSpec.ZOOMED_THRESHOLD) {
                  val panChange = event.calculatePan()
                  if (!pastTouchSlop) {
                    totalPan += panChange
                    if (totalPan.getDistance() > touchSlop) {
                      pastTouchSlop = true
                    }
                  }
                  if (pastTouchSlop && panChange != Offset.Zero) {
                    didTransform = true
                    cancelZoomAnimation()
                    val maxPanX = ((size.width * (currentScale - 1f)) / 2f).coerceAtLeast(0f)
                    val maxPanY = ((size.height * (currentScale - 1f)) / 2f).coerceAtLeast(0f)
                    val nextX = (liveOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX)

                    // Smooth vertical scrolling through LazyColumn with edge-slack panOffset.y
                    var remainingY = panChange.y
                    var nextY = liveOffset.y
                    if (nextY > 0f && remainingY < 0f) {
                      val reduce = minOf(nextY, -remainingY)
                      nextY -= reduce
                      remainingY += reduce
                    } else if (nextY < 0f && remainingY > 0f) {
                      val reduce = minOf(-nextY, remainingY)
                      nextY += reduce
                      remainingY -= reduce
                    }
                    if (remainingY != 0f) {
                      val requestedScroll = -remainingY / currentScale
                      val consumedScroll = listState.dispatchRawDelta(requestedScroll)
                      val leftoverPixels = (consumedScroll - requestedScroll) * currentScale
                      nextY = (nextY + leftoverPixels).coerceIn(-maxPanY, maxPanY)
                    }

                    panOffset = Offset(x = nextX, y = nextY)
                    event.changes.forEach { if (it.pressed) it.consume() }
                  }
                }
              } while (event.changes.any { it.pressed })

              if (didTransform && liveScale <= ReaderZoomSpec.ZOOMED_THRESHOLD) {
                resetZoomImmediate()
              }
            }
          }
          .pointerInput(session.comic.id) {
            detectTapGestures(
              onDoubleTap = { tap ->
                handleDoubleTapZoom(tap, size, isWebtoon = true)
              },
              onTap = {
                hudVisible = !hudVisible
                if (!hudVisible) settingsPanelVisible = false
              },
            )
          },
      ) {
        LazyColumn(
          state = listState,
          userScrollEnabled = !isZoomed,
          modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
              scaleX = zoomScale
              scaleY = zoomScale
              translationX = panOffset.x
              translationY = panOffset.y
            },
        ) {
          itemsIndexed(session.pages, key = { index, _ -> index }) { index, source ->
            ComicPageImage(
              session = session,
              source = source,
              pageNumber = index + 1,
              autoCropBorders = autoCropBorders,
              contentScale = ContentScale.FillWidth,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }
    } else {
      // Paged Manga (RTL) or Comic (LTR) mode with automatic Landscape Dual-Page Spreads
      val isRtl = readingMode == "RTL"
      HorizontalPager(
        state = pagerState,
        reverseLayout = isRtl,
        userScrollEnabled = !isZoomed,
        modifier = Modifier.fillMaxSize(),
      ) { spreadIdx ->
        val spread = safeSpreads[spreadIdx]
        val isActiveSpread = spreadIdx == pagerState.currentPage
        ZoomableSpreadPage(
          session = session,
          spread = spread,
          isRtl = isRtl,
          autoCropBorders = autoCropBorders,
          scale = if (isActiveSpread) zoomScale else ReaderZoomSpec.MIN_ZOOM,
          offset = if (isActiveSpread) panOffset else Offset.Zero,
          onTransform = { nextScale, nextOffset ->
            cancelZoomAnimation()
            zoomScale = nextScale
            panOffset = nextOffset
          },
          onGestureEnded = {
            if (zoomScale <= ReaderZoomSpec.ZOOMED_THRESHOLD) {
              resetZoomImmediate()
            }
          },
          onDoubleTap = { tap, container ->
            handleDoubleTapZoom(tap, container, isWebtoon = false)
          },
          onTapCenter = {
            hudVisible = !hudVisible
            if (!hudVisible) settingsPanelVisible = false
          },
          onTapLeft = {
            val delta = if (isRtl) 1 else -1
            stepSpread(delta)
          },
          onTapRight = {
            val delta = if (isRtl) -1 else 1
            stepSpread(delta)
          },
        )
      }
    }

    // Top Reader HUD
    AnimatedVisibility(
      visible = hudVisible,
      enter = slideInVertically { -it },
      exit = slideOutVertically { -it },
      modifier = Modifier.align(Alignment.TopCenter),
    ) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Surface900.copy(alpha = 0.94f),
        border = BorderStroke(0.5.dp, Zinc800),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("offline_reader_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.cd_back),
              tint = Zinc100,
            )
          }

          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = session.comic.title,
              style = MaterialTheme.typography.titleSmall,
              color = Zinc100,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            val pageIndicatorText = when (activeSpread) {
              is ReaderSpread.Pair -> {
                val firstNum = activeSpread.firstPageIndex + 1
                val secondNum = activeSpread.secondPageIndex + 1
                "${session.comic.format} · Pages $firstNum–$secondNum of $pageCount"
              }
              else -> "${session.comic.format} · Page ${currentPage + 1} of $pageCount"
            }
            Text(
              text = pageIndicatorText,
              style = MaterialTheme.typography.labelSmall,
              color = Zinc400,
            )
          }

          if (readingMode == "WEBTOON") {
            IconButton(
              onClick = { autoScrollActive = !autoScrollActive },
              modifier = Modifier.testTag("offline_reader_autoscroll_button"),
            ) {
              Icon(
                imageVector = if (autoScrollActive) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = stringResource(R.string.offline_auto_scroll),
                tint = if (autoScrollActive) Emerald400 else Zinc100,
              )
            }
          }

          IconButton(
            onClick = { onTranslateInKomaTl(session.comic) },
            modifier = Modifier.testTag("offline_reader_translate_komatl_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Translate,
              contentDescription = stringResource(R.string.action_translate_in_komatl),
              tint = Emerald400,
            )
          }

          IconButton(
            onClick = { settingsPanelVisible = !settingsPanelVisible },
            modifier = Modifier.testTag("offline_reader_settings_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Tune,
              contentDescription = "Reader Controls",
              tint = if (settingsPanelVisible) Indigo400 else Zinc100,
            )
          }
        }
      }
    }

    // Bottom Scrubber & Reader Controls Sheet
    AnimatedVisibility(
      visible = hudVisible,
      enter = slideInVertically { it },
      exit = slideOutVertically { it },
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Surface900.copy(alpha = 0.96f),
        border = BorderStroke(0.5.dp, Zinc800),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          // Reading Mode Switcher
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf(
              "WEBTOON" to stringResource(R.string.offline_mode_webtoon),
              "RTL" to stringResource(R.string.offline_mode_rtl),
              "LTR" to stringResource(R.string.offline_mode_ltr),
            ).forEach { (modeKey, modeLabel) ->
              val selected = readingMode == modeKey
              Surface(
                color = if (selected) Blue500 else Surface700,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable { readingMode = modeKey }
                  .testTag("offline_mode_$modeKey"),
              ) {
                Box(
                  modifier = Modifier.padding(vertical = 8.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = modeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) Zinc100 else Zinc400,
                    maxLines = 1,
                  )
                }
              }
            }
          }

          // Zoom Controls Toolbar (- | 100% | +)
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.ZoomIn,
                contentDescription = null,
                tint = if (isZoomed) Indigo400 else Zinc400,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = stringResource(R.string.offline_zoom_label),
                style = MaterialTheme.typography.labelLarge,
                color = if (isZoomed) Zinc100 else Zinc400,
              )
            }

            Surface(
              color = Surface800,
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(
                width = 1.dp,
                color = if (isZoomed) Indigo400.copy(alpha = 0.65f) else Zinc800,
              ),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
              ) {
                val canZoomOut = zoomScale > ReaderZoomSpec.MIN_ZOOM + 0.01f
                val canZoomIn = zoomScale < ReaderZoomSpec.MAX_ZOOM - 0.01f

                IconButton(
                  onClick = { stepZoomHud(ReaderZoomSpec.stepZoomOut(zoomScale)) },
                  enabled = canZoomOut,
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("offline_zoom_out_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Remove,
                    contentDescription = stringResource(R.string.offline_zoom_out),
                    tint = if (canZoomOut) Zinc100 else Zinc400.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp),
                  )
                }

                Box(
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 68.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                      onClickLabel = stringResource(R.string.offline_zoom_reset),
                    ) {
                      animateZoomTo(ReaderZoomSpec.MIN_ZOOM, Offset.Zero)
                    }
                    .padding(horizontal = 10.dp)
                    .testTag("offline_zoom_reset_button"),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = ReaderZoomSpec.formatZoomPercent(zoomScale),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isZoomed) Indigo400 else Zinc100,
                    maxLines = 1,
                  )
                }

                IconButton(
                  onClick = { stepZoomHud(ReaderZoomSpec.stepZoomIn(zoomScale)) },
                  enabled = canZoomIn,
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("offline_zoom_in_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.offline_zoom_in),
                    tint = if (canZoomIn) Zinc100 else Zinc400.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }
          }

          // Live Page Scrubber Slider
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "${currentPage + 1}",
              style = MaterialTheme.typography.labelMedium,
              color = Indigo400,
            )
            Slider(
              value = currentPage.toFloat(),
              onValueChange = { jumpToPage(it.toInt()) },
              valueRange = 0f..(pageCount - 1).coerceAtLeast(1).toFloat(),
              colors = SliderDefaults.colors(
                thumbColor = Indigo400,
                activeTrackColor = Indigo400,
                inactiveTrackColor = Surface700,
              ),
              modifier = Modifier
                .weight(1f)
                .testTag("offline_page_scrubber"),
            )
            Text(
              text = "$pageCount",
              style = MaterialTheme.typography.labelMedium,
              color = Zinc400,
            )
          }

          // Expandable Tune Panel: Auto-Scroll speed, Brightness override, Auto Crop, Dual-Page, Keep Screen On, Volume Keys
          AnimatedVisibility(visible = settingsPanelVisible) {
            Surface(
              color = Surface800,
              shape = MaterialTheme.shapes.medium,
              border = BorderStroke(1.dp, Zinc800),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier
                  .heightIn(max = 260.dp)
                  .verticalScroll(rememberScrollState())
                  .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (readingMode == "WEBTOON") {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = "${stringResource(R.string.offline_auto_scroll)}: ${autoScrollSpeed.toInt()}x",
                      style = MaterialTheme.typography.labelLarge,
                      color = Zinc100,
                      modifier = Modifier.width(124.dp),
                    )
                    Slider(
                      value = autoScrollSpeed,
                      onValueChange = { autoScrollSpeed = it },
                      valueRange = 1f..12f,
                      modifier = Modifier.weight(1f),
                    )
                  }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    imageVector = Icons.Filled.Brightness6,
                    contentDescription = null,
                    tint = Zinc400,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = stringResource(R.string.offline_brightness),
                    style = MaterialTheme.typography.labelLarge,
                    color = Zinc100,
                    modifier = Modifier.width(96.dp),
                  )
                  Slider(
                    value = if (brightnessOverride < 0f) 0.5f else brightnessOverride,
                    onValueChange = { brightnessOverride = it },
                    valueRange = 0.05f..1f,
                    modifier = Modifier.weight(1f),
                  )
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = stringResource(R.string.offline_auto_crop_borders),
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc100,
                  )
                  Switch(
                    checked = autoCropBorders,
                    onCheckedChange = onToggleAutoCropBorders,
                    modifier = Modifier.testTag("offline_auto_crop_switch"),
                  )
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = stringResource(R.string.offline_dual_page_landscape),
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc100,
                  )
                  Switch(
                    checked = dualPageInLandscape,
                    onCheckedChange = onToggleDualPageInLandscape,
                    modifier = Modifier.testTag("offline_dual_page_switch"),
                  )
                }

                if (dualPageInLandscape) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = stringResource(R.string.offline_offset_cover_page),
                      style = MaterialTheme.typography.bodySmall,
                      color = Zinc100,
                    )
                    Switch(
                      checked = offsetCoverPage,
                      onCheckedChange = onToggleOffsetCoverPage,
                      modifier = Modifier.testTag("offline_offset_cover_switch"),
                    )
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = stringResource(R.string.offline_keep_screen_on),
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc100,
                  )
                  Switch(checked = keepScreenOn, onCheckedChange = onToggleKeepScreenOn)
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = stringResource(R.string.offline_volume_keys),
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc100,
                  )
                  Switch(checked = volumeKeyNavEnabled, onCheckedChange = onToggleVolumeKeyNav)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ZoomableSpreadPage(
  session: ComicReaderSession,
  spread: ReaderSpread,
  isRtl: Boolean,
  autoCropBorders: Boolean,
  scale: Float,
  offset: Offset,
  onTransform: (nextScale: Float, nextOffset: Offset) -> Unit,
  onGestureEnded: () -> Unit,
  onDoubleTap: (tapOffset: Offset, containerSize: IntSize) -> Unit,
  onTapCenter: () -> Unit,
  onTapLeft: () -> Unit,
  onTapRight: () -> Unit,
) {
  val liveScale by rememberUpdatedState(scale)
  val liveOffset by rememberUpdatedState(offset)
  val liveOnTransform by rememberUpdatedState(onTransform)
  val liveOnGestureEnded by rememberUpdatedState(onGestureEnded)
  val liveOnDoubleTap by rememberUpdatedState(onDoubleTap)
  val liveOnTapCenter by rememberUpdatedState(onTapCenter)
  val liveOnTapLeft by rememberUpdatedState(onTapLeft)
  val liveOnTapRight by rememberUpdatedState(onTapRight)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .pointerInput(spread) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
          var pastTouchSlop = false
          var totalPan = Offset.Zero
          val touchSlop = viewConfiguration.touchSlop
          var didTransform = false

          do {
            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
            val pressedCount = event.changes.count { it.pressed }
            val currentScale = liveScale

            if (pressedCount >= 2) {
              pastTouchSlop = true
              didTransform = true
              val zoomChange = event.calculateZoom()
              val panChange = event.calculatePan()
              val centroid = event.calculateCentroid(useCurrent = false)
              val nextScale = (currentScale * zoomChange).coerceIn(
                ReaderZoomSpec.MIN_ZOOM,
                ReaderZoomSpec.MAX_ZOOM,
              )
              val scaleFactor = nextScale / currentScale.coerceAtLeast(ReaderZoomSpec.MIN_ZOOM)
              val center = Offset(size.width / 2f, size.height / 2f)
              val focal = if (centroid != Offset.Unspecified) centroid - center else Offset.Zero
              val rawOffset = (liveOffset - focal) * scaleFactor + focal + panChange
              val nextOffset = if (nextScale > ReaderZoomSpec.ZOOMED_THRESHOLD) {
                val maxPanX = ((size.width * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                val maxPanY = ((size.height * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                Offset(
                  x = rawOffset.x.coerceIn(-maxPanX, maxPanX),
                  y = rawOffset.y.coerceIn(-maxPanY, maxPanY),
                )
              } else {
                Offset.Zero
              }
              liveOnTransform(nextScale, nextOffset)
              event.changes.forEach { if (it.pressed) it.consume() }
            } else if (pressedCount == 1 && currentScale > ReaderZoomSpec.ZOOMED_THRESHOLD) {
              val panChange = event.calculatePan()
              if (!pastTouchSlop) {
                totalPan += panChange
                if (totalPan.getDistance() > touchSlop) {
                  pastTouchSlop = true
                }
              }
              if (pastTouchSlop && panChange != Offset.Zero) {
                didTransform = true
                val maxPanX = ((size.width * (currentScale - 1f)) / 2f).coerceAtLeast(0f)
                val maxPanY = ((size.height * (currentScale - 1f)) / 2f).coerceAtLeast(0f)
                val nextOffset = Offset(
                  x = (liveOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                  y = (liveOffset.y + panChange.y).coerceIn(-maxPanY, maxPanY),
                )
                liveOnTransform(currentScale, nextOffset)
                event.changes.forEach { if (it.pressed) it.consume() }
              }
            }
          } while (event.changes.any { it.pressed })

          if (didTransform) {
            liveOnGestureEnded()
          }
        }
      }
      .pointerInput(spread) {
        detectTapGestures(
          onDoubleTap = { tap ->
            liveOnDoubleTap(tap, size)
          },
          onTap = { tap ->
            if (liveScale > ReaderZoomSpec.ZOOMED_THRESHOLD) {
              liveOnTapCenter()
            } else {
              val width = size.width.toFloat().coerceAtLeast(1f)
              when {
                tap.x < width * 0.28f -> liveOnTapLeft()
                tap.x > width * 0.72f -> liveOnTapRight()
                else -> liveOnTapCenter()
              }
            }
          },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    val transformModifier = Modifier.graphicsLayer {
      scaleX = scale
      scaleY = scale
      translationX = offset.x
      translationY = offset.y
    }

    when (spread) {
      is ReaderSpread.Single -> {
        val pageSource = session.pages.getOrNull(spread.pageIndex)
        if (pageSource != null) {
          ComicPageImage(
            session = session,
            source = pageSource,
            pageNumber = spread.pageIndex + 1,
            autoCropBorders = autoCropBorders,
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .fillMaxSize()
              .then(transformModifier),
          )
        }
      }

      is ReaderSpread.Pair -> {
        // RTL Manga: [Page N+1 | Page N], LTR Comic: [Page N | Page N+1]
        val leftIndex = if (isRtl) spread.secondPageIndex else spread.firstPageIndex
        val rightIndex = if (isRtl) spread.firstPageIndex else spread.secondPageIndex
        val leftSource = session.pages.getOrNull(leftIndex)
        val rightSource = session.pages.getOrNull(rightIndex)

        Row(
          modifier = Modifier
            .fillMaxSize()
            .then(transformModifier),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (leftSource != null) {
            ComicPageImage(
              session = session,
              source = leftSource,
              pageNumber = leftIndex + 1,
              autoCropBorders = autoCropBorders,
              contentScale = ContentScale.Fit,
              alignment = Alignment.CenterEnd,
              modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            )
          }
          if (rightSource != null) {
            ComicPageImage(
              session = session,
              source = rightSource,
              pageNumber = rightIndex + 1,
              autoCropBorders = autoCropBorders,
              contentScale = ContentScale.Fit,
              alignment = Alignment.CenterStart,
              modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            )
          }
        }
      }
    }
  }
}

private sealed interface ZipPageLoadState {
  data object Loading : ZipPageLoadState
  data class Ready(val bitmap: Bitmap) : ZipPageLoadState
  data object Failed : ZipPageLoadState
}

private sealed interface PdfPageLoadState {
  data object Loading : PdfPageLoadState
  data class Ready(val file: File) : PdfPageLoadState
  data object Failed : PdfPageLoadState
}

@Composable
private fun ComicPageImage(
  session: ComicReaderSession,
  source: ComicPageSource,
  pageNumber: Int,
  autoCropBorders: Boolean,
  contentScale: ContentScale,
  modifier: Modifier = Modifier,
  alignment: Alignment = Alignment.Center,
) {
  val context = LocalContext.current
  val readerImageLoader = remember(context) { ReaderImagePipeline.getImageLoader(context) }
  val isWebtoonFillWidth = contentScale == ContentScale.FillWidth
  val placeholderModifier = if (isWebtoonFillWidth) {
    modifier.height(380.dp)
  } else {
    modifier
  }

  when (source) {
    is ComicPageSource.ZipEntryPage -> {
      var retryAttempt by remember(session, source.pageIndex) { mutableIntStateOf(0) }
      val initialCached = remember(session, source.pageIndex, autoCropBorders, retryAttempt) {
        if (!autoCropBorders && retryAttempt == 0) {
          session.getCachedZipPageBitmap(source.pageIndex)
        } else {
          null
        }
      }
      val loadState by produceState<ZipPageLoadState>(
        initialValue = initialCached?.let { ZipPageLoadState.Ready(it) } ?: ZipPageLoadState.Loading,
        key1 = session,
        key2 = source.pageIndex,
        key3 = Pair(autoCropBorders, retryAttempt),
      ) {
        if (initialCached != null && !autoCropBorders && retryAttempt == 0) {
          value = ZipPageLoadState.Ready(initialCached)
        } else {
          value = ZipPageLoadState.Loading
          val bmp = session.decodeZipPageBitmap(
            pageIndex = source.pageIndex,
            entryName = source.entryName,
            autoCropBorders = autoCropBorders,
            forceReload = retryAttempt > 0,
          )
          value = if (bmp != null && !bmp.isRecycled) {
            ZipPageLoadState.Ready(bmp)
          } else {
            ZipPageLoadState.Failed
          }
        }
      }

      when (val state = loadState) {
        is ZipPageLoadState.Ready -> {
          val imageBitmap = remember(state.bitmap) { state.bitmap.asImageBitmap() }
          Image(
            bitmap = imageBitmap,
            contentDescription = "Page $pageNumber",
            contentScale = contentScale,
            alignment = alignment,
            filterQuality = FilterQuality.High,
            modifier = modifier,
          )
        }

        ZipPageLoadState.Loading -> {
          PageLoadingPlaceholder(modifier = placeholderModifier)
        }

        ZipPageLoadState.Failed -> {
          PageRetryPlaceholder(
            pageNumber = pageNumber,
            onRetry = { retryAttempt++ },
            modifier = placeholderModifier,
          )
        }
      }
    }

    is ComicPageSource.FilePage -> {
      CoilPageImageWithState(
        data = source.file,
        pageNumber = pageNumber,
        autoCropBorders = autoCropBorders,
        contentScale = contentScale,
        alignment = alignment,
        imageLoader = readerImageLoader,
        modifier = modifier,
      )
    }

    is ComicPageSource.UriPage -> {
      CoilPageImageWithState(
        data = source.uri,
        pageNumber = pageNumber,
        autoCropBorders = autoCropBorders,
        contentScale = contentScale,
        alignment = alignment,
        imageLoader = readerImageLoader,
        modifier = modifier,
      )
    }

    is ComicPageSource.PdfPage -> {
      var retryAttempt by remember(session, source.pageIndex) { mutableIntStateOf(0) }
      val pdfState by produceState<PdfPageLoadState>(
        initialValue = PdfPageLoadState.Loading,
        key1 = session,
        key2 = source.pageIndex,
        key3 = retryAttempt,
      ) {
        value = PdfPageLoadState.Loading
        val rendered = session.renderPdfPageToFile(source.pageIndex)
        value = if (rendered != null && rendered.exists() && rendered.length() > 0L) {
          PdfPageLoadState.Ready(rendered)
        } else {
          PdfPageLoadState.Failed
        }
      }

      when (val state = pdfState) {
        is PdfPageLoadState.Ready -> {
          CoilPageImageWithState(
            data = state.file,
            pageNumber = pageNumber,
            autoCropBorders = autoCropBorders,
            contentScale = contentScale,
            alignment = alignment,
            imageLoader = readerImageLoader,
            modifier = modifier,
          )
        }

        PdfPageLoadState.Loading -> {
          PageLoadingPlaceholder(modifier = placeholderModifier)
        }

        PdfPageLoadState.Failed -> {
          PageRetryPlaceholder(
            pageNumber = pageNumber,
            onRetry = { retryAttempt++ },
            modifier = placeholderModifier,
          )
        }
      }
    }
  }
}

@Composable
private fun CoilPageImageWithState(
  data: Any,
  pageNumber: Int,
  autoCropBorders: Boolean,
  contentScale: ContentScale,
  alignment: Alignment,
  imageLoader: coil.ImageLoader,
  modifier: Modifier,
) {
  val context = LocalContext.current
  var retryAttempt by remember(data) { mutableIntStateOf(0) }
  val request = remember(context, data, autoCropBorders, retryAttempt) {
    ReaderImagePipeline.buildHighResPageRequest(
      context = context,
      data = data,
      autoCropBorders = autoCropBorders,
      retryAttempt = retryAttempt,
    )
  }
  var painterState by remember(request) {
    mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Loading(null))
  }

  val isWebtoonFillWidth = contentScale == ContentScale.FillWidth
  val isLoaded = painterState is AsyncImagePainter.State.Success
  val containerModifier = if (isWebtoonFillWidth && !isLoaded) {
    modifier.height(380.dp)
  } else {
    modifier
  }

  Box(
    modifier = containerModifier,
    contentAlignment = Alignment.Center,
  ) {
    AsyncImage(
      model = request,
      imageLoader = imageLoader,
      contentDescription = "Page $pageNumber",
      contentScale = contentScale,
      alignment = alignment,
      filterQuality = FilterQuality.High,
      onState = { painterState = it },
      modifier = if (isWebtoonFillWidth) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
    )

    when (painterState) {
      is AsyncImagePainter.State.Loading,
      AsyncImagePainter.State.Empty -> {
        CircularProgressIndicator(
          color = Indigo400.copy(alpha = 0.85f),
          strokeWidth = 2.dp,
          modifier = Modifier.size(28.dp),
        )
      }

      is AsyncImagePainter.State.Error -> {
        PageRetryPlaceholder(
          pageNumber = pageNumber,
          onRetry = { retryAttempt++ },
          modifier = Modifier.fillMaxSize(),
        )
      }

      is AsyncImagePainter.State.Success -> Unit
    }
  }
}

@Composable
private fun PageLoadingPlaceholder(modifier: Modifier = Modifier) {
  Box(
    modifier = modifier,
    contentAlignment = Alignment.Center,
  ) {
    CircularProgressIndicator(
      color = Indigo400.copy(alpha = 0.85f),
      strokeWidth = 2.dp,
      modifier = Modifier.size(28.dp),
    )
  }
}

@Composable
private fun PageRetryPlaceholder(
  pageNumber: Int,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = Surface900,
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.dp, Zinc800),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "${stringResource(R.string.offline_page_load_failed)} · #$pageNumber",
          style = MaterialTheme.typography.bodySmall,
          color = Zinc400,
        )
        FilledTonalButton(
          onClick = onRetry,
          colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = Indigo400.copy(alpha = 0.2f),
            contentColor = Zinc100,
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("offline_page_retry_button_$pageNumber"),
        ) {
          Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = null,
            tint = Indigo400,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.offline_page_tap_to_retry),
            style = MaterialTheme.typography.labelLarge,
            color = Zinc100,
          )
        }
      }
    }
  }
}
