package com.example.data.reader

import java.math.BigInteger
import java.util.Locale

/**
 * Natural numeric comparator ensuring "ch2" < "ch10", "page_2.jpg" < "page_10.jpg",
 * "1.jpg" < "2.jpg" < "10.jpg" < "100.jpg", and "00001.jpg" < "00002.jpg".
 */
object NaturalOrderComparator : Comparator<String> {
  private val TOKEN_REGEX = Regex("""(\d+)|(\D+)""")

  override fun compare(a: String?, b: String?): Int {
    if (a == b) return 0
    if (a == null) return -1
    if (b == null) return 1
    return compareNatural(a, b)
  }

  /**
   * Dedicated comic page comparator for archive entries (.cbz, .zip, .cbr) and folder files:
   * - Normalizes path separators and ignores folder prefixes (compares filename leaf first).
   * - Splits numeric chunks so `1, 2, ..., 10, ..., 100` and `00001.jpg, 00002.jpg` always
   *   sort strictly in numeric ascending order, ignoring case.
   * - Strips file extension before comparing stems so `1.jpg` sorts before `1-2.jpg`.
   * - Falls back to extension and normalized full path for deterministic tie-breaking.
   */
  val PageNameComparator: Comparator<String> = Comparator { rawA, rawB ->
    if (rawA == rawB) return@Comparator 0
    if (rawA == null) return@Comparator -1
    if (rawB == null) return@Comparator 1

    val normA = rawA.replace('\\', '/').trim()
    val normB = rawB.replace('\\', '/').trim()
    val leafA = normA.substringAfterLast('/')
    val leafB = normB.substringAfterLast('/')

    val stemA = leafA.substringBeforeLast('.', leafA)
    val stemB = leafB.substringBeforeLast('.', leafB)

    val stemCmp = compareNatural(stemA, stemB)
    if (stemCmp != 0) return@Comparator stemCmp

    val extA = leafA.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val extB = leafB.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val extCmp = extA.compareTo(extB)
    if (extCmp != 0) return@Comparator extCmp

    compareNatural(normA, normB)
  }

  private fun compareNatural(a: String, b: String): Int {
    val tokensA = TOKEN_REGEX.findAll(a).map { it.value }.toList()
    val tokensB = TOKEN_REGEX.findAll(b).map { it.value }.toList()
    val count = minOf(tokensA.size, tokensB.size)

    for (i in 0 until count) {
      val ta = tokensA[i]
      val tb = tokensB[i]
      val numA = parseDigitsOrNull(ta)
      val numB = parseDigitsOrNull(tb)

      val cmp = if (numA != null && numB != null) {
        numA.compareTo(numB)
      } else {
        ta.lowercase(Locale.ROOT).compareTo(tb.lowercase(Locale.ROOT))
      }
      if (cmp != 0) return cmp
    }
    return tokensA.size.compareTo(tokensB.size)
  }

  private fun parseDigitsOrNull(token: String): BigInteger? {
    if (token.isEmpty() || !token[0].isDigit()) return null
    return token.toBigIntegerOrNull()
  }
}
