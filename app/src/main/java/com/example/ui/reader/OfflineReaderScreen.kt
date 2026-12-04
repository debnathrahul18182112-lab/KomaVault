package com.example.ui.reader

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.reader.AutoCropBordersTransformation
import com.example.data.reader.ComicPageSource
import com.example.data.reader.ComicReaderSession
import com.example.data.reader.ImageCropUtil
import com.example.data.reader.ReaderSpread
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

  var widePageIndices by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }
  var hasScannedWidePages by remember(session) { mutableStateOf(false) }

  val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentPage)

  BackHandler { onClose() }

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
      .background(Surface950),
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

    // Sync position when switching modes
    LaunchedEffect(readingMode) {
      autoScrollActive = false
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

    if (readingMode == "WEBTOON") {
      // Gapless vertical long-strip Webtoon mode with pinch/double-tap zoom
      var zoomScale by remember { mutableFloatStateOf(1f) }
      var panOffset by remember { mutableStateOf(Offset.Zero) }

      LazyColumn(
        state = listState,
        modifier = Modifier
          .fillMaxSize()
          .pointerInput(Unit) {
            detectTapGestures(
              onDoubleTap = {
                if (zoomScale > 1.1f) {
                  zoomScale = 1f
                  panOffset = Offset.Zero
                } else {
                  zoomScale = 2.2f
                }
              },
              onTap = {
                hudVisible = !hudVisible
                if (!hudVisible) settingsPanelVisible = false
              },
            )
          }
          .pointerInput(zoomScale) {
            if (zoomScale > 1.05f) {
              detectTransformGestures { _, pan, zoom, _ ->
                val newScale = (zoomScale * zoom).coerceIn(1f, 3f)
                zoomScale = newScale
                panOffset = if (newScale > 1.05f) {
                  Offset(
                    x = (panOffset.x + pan.x).coerceIn(-600f, 600f),
                    y = 0f,
                  )
                } else {
                  Offset.Zero
                }
              }
            }
          }
          .graphicsLayer {
            scaleX = zoomScale
            scaleY = zoomScale
            translationX = panOffset.x
          },
      ) {
        itemsIndexed(session.pages, key = { index, _ -> index }) { _, source ->
          ComicPageImage(
            session = session,
            source = source,
            autoCropBorders = autoCropBorders,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    } else {
      // Paged Manga (RTL) or Comic (LTR) mode with automatic Landscape Dual-Page Spreads
      val isRtl = readingMode == "RTL"
      HorizontalPager(
        state = pagerState,
        reverseLayout = isRtl,
        modifier = Modifier.fillMaxSize(),
      ) { spreadIdx ->
        val spread = safeSpreads[spreadIdx]
        ZoomableSpreadPage(
          session = session,
          spread = spread,
          isRtl = isRtl,
          autoCropBorders = autoCropBorders,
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
  onTapCenter: () -> Unit,
  onTapLeft: () -> Unit,
  onTapRight: () -> Unit,
) {
  var scale by remember(spread) { mutableFloatStateOf(1f) }
  var offset by remember(spread) { mutableStateOf(Offset.Zero) }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .pointerInput(spread) {
        detectTapGestures(
          onDoubleTap = {
            if (scale > 1.1f) {
              scale = 1f
              offset = Offset.Zero
            } else {
              scale = 2.5f
            }
          },
          onTap = { tap ->
            if (scale > 1.1f) {
              onTapCenter()
            } else {
              val width = size.width.toFloat().coerceAtLeast(1f)
              when {
                tap.x < width * 0.28f -> onTapLeft()
                tap.x > width * 0.72f -> onTapRight()
                else -> onTapCenter()
              }
            }
          },
        )
      }
      .pointerInput(spread) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          do {
            val event = awaitPointerEvent()
            val pressedCount = event.changes.count { it.pressed }
            if (pressedCount >= 2 || scale > 1.05f) {
              val zoomChange = event.calculateZoom()
              val panChange = event.calculatePan()
              if (zoomChange != 1f || (scale > 1.05f && panChange != Offset.Zero)) {
                val nextScale = (scale * zoomChange).coerceIn(1f, 3.5f)
                scale = nextScale
                offset = if (nextScale > 1.05f) {
                  val maxPanX = (size.width * (nextScale - 1f) * 0.55f).coerceAtLeast(300f)
                  val maxPanY = (size.height * (nextScale - 1f) * 0.55f).coerceAtLeast(300f)
                  Offset(
                    x = (offset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                    y = (offset.y + panChange.y).coerceIn(-maxPanY, maxPanY),
                  )
                } else {
                  Offset.Zero
                }
                event.changes.forEach { change ->
                  if (change.pressed) change.consume()
                }
              }
            }
          } while (event.changes.any { it.pressed })
        }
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

@Composable
private fun ComicPageImage(
  session: ComicReaderSession,
  source: ComicPageSource,
  autoCropBorders: Boolean,
  contentScale: ContentScale,
  modifier: Modifier = Modifier,
  alignment: Alignment = Alignment.Center,
) {
  val context = LocalContext.current
  val transformations = remember(autoCropBorders) {
    if (autoCropBorders) listOf(AutoCropBordersTransformation) else emptyList()
  }

  when (source) {
    is ComicPageSource.FilePage -> {
      AsyncImage(
        model = ImageRequest.Builder(context)
          .data(source.file)
          .transformations(transformations)
          .crossfade(false)
          .build(),
        contentDescription = "Comic page",
        contentScale = contentScale,
        alignment = alignment,
        modifier = modifier,
      )
    }

    is ComicPageSource.UriPage -> {
      AsyncImage(
        model = ImageRequest.Builder(context)
          .data(source.uri)
          .transformations(transformations)
          .crossfade(false)
          .build(),
        contentDescription = "Comic page",
        contentScale = contentScale,
        alignment = alignment,
        modifier = modifier,
      )
    }

    is ComicPageSource.PdfPage -> {
      val renderedFile by produceState<File?>(initialValue = null, key1 = session, key2 = source.pageIndex) {
        value = session.renderPdfPageToFile(source.pageIndex)
      }

      if (renderedFile != null) {
        AsyncImage(
          model = ImageRequest.Builder(context)
            .data(renderedFile)
            .transformations(transformations)
            .crossfade(false)
            .build(),
          contentDescription = "PDF Page ${source.pageIndex + 1}",
          contentScale = contentScale,
          alignment = alignment,
          modifier = modifier,
        )
      } else {
        Box(
          modifier = modifier
            .fillMaxWidth()
            .height(360.dp),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator(color = Indigo400, strokeWidth = 2.dp)
        }
      }
    }
  }
}
