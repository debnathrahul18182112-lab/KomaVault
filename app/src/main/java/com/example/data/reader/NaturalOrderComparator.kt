package com.example.data.reader

/**
 * Natural alphanumeric comparator ensuring "ch2" < "ch10" and "page_2.jpg" < "page_10.jpg".
 */
object NaturalOrderComparator : Comparator<String> {
  private val TOKEN_REGEX = Regex("""(\d+)|(\D+)""")

  override fun compare(a: String?, b: String?): Int {
    if (a == b) return 0
    if (a == null) return -1
    if (b == null) return 1

    val tokensA = TOKEN_REGEX.findAll(a).map { it.value }.toList()
    val tokensB = TOKEN_REGEX.findAll(b).map { it.value }.toList()
    val count = minOf(tokensA.size, tokensB.size)

    for (i in 0 until count) {
      val ta = tokensA[i]
      val tb = tokensB[i]
      val numA = ta.toBigIntegerOrNull()
      val numB = tb.toBigIntegerOrNull()

      val cmp = if (numA != null && numB != null) {
        numA.compareTo(numB)
      } else {
        ta.compareTo(tb, ignoreCase = true)
      }
      if (cmp != 0) return cmp
    }
    return tokensA.size.compareTo(tokensB.size)
  }
}
