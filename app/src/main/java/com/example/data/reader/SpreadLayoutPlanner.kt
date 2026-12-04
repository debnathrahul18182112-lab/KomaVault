package com.example.data.reader

/**
 * Represents a single rendered slot in Paged Offline Reader mode (either a solo page/spread
 * or two paired portrait pages displayed side-by-side in landscape).
 */
sealed interface ReaderSpread {
  val primaryPageIndex: Int
  val pageIndices: List<Int>

  data class Single(
    val pageIndex: Int,
    val isWideSpread: Boolean = false,
  ) : ReaderSpread {
    override val primaryPageIndex: Int get() = pageIndex
    override val pageIndices: List<Int> get() = listOf(pageIndex)
  }

  data class Pair(
    val firstPageIndex: Int,
    val secondPageIndex: Int,
  ) : ReaderSpread {
    override val primaryPageIndex: Int get() = firstPageIndex
    override val pageIndices: List<Int> get() = listOf(firstPageIndex, secondPageIndex)
  }
}

/**
 * Builds single or dual-page landscape spreads cleanly, keeping wide double-page spreads
 * (width > height * 1.15f) solo full-width and optionally keeping page 1 (cover) solo.
 */
object SpreadLayoutPlanner {

  const val WIDE_SPREAD_ASPECT_THRESHOLD = 1.15f

  fun isWideSpread(aspectRatio: Float?): Boolean =
    aspectRatio != null && aspectRatio > WIDE_SPREAD_ASPECT_THRESHOLD

  fun buildSpreads(
    pageCount: Int,
    dualPageEnabled: Boolean,
    widePageIndices: Set<Int>,
    offsetCoverPage: Boolean,
  ): List<ReaderSpread> {
    if (pageCount <= 0) return emptyList()
    if (!dualPageEnabled) {
      return List(pageCount) { idx ->
        ReaderSpread.Single(pageIndex = idx, isWideSpread = idx in widePageIndices)
      }
    }

    val spreads = ArrayList<ReaderSpread>(pageCount)
    var index = 0

    if (offsetCoverPage && index < pageCount) {
      spreads += ReaderSpread.Single(pageIndex = 0, isWideSpread = 0 in widePageIndices)
      index = 1
    }

    while (index < pageCount) {
      val currentIsWide = index in widePageIndices
      if (currentIsWide) {
        spreads += ReaderSpread.Single(pageIndex = index, isWideSpread = true)
        index += 1
      } else if (index + 1 < pageCount && (index + 1) !in widePageIndices) {
        spreads += ReaderSpread.Pair(firstPageIndex = index, secondPageIndex = index + 1)
        index += 2
      } else {
        spreads += ReaderSpread.Single(pageIndex = index, isWideSpread = false)
        index += 1
      }
    }

    return spreads
  }

  fun spreadIndexForPage(spreads: List<ReaderSpread>, pageIndex: Int): Int {
    if (spreads.isEmpty()) return 0
    val direct = spreads.indexOfFirst { pageIndex in it.pageIndices }
    if (direct >= 0) return direct
    return spreads.indexOfLast { it.primaryPageIndex <= pageIndex }.coerceAtLeast(0)
  }
}
