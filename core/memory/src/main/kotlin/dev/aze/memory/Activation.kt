package dev.aze.memory

import kotlin.math.ln
import kotlin.math.pow

/** ACT-R base-level activation: rises with each use and fades as uses age. */
fun activation(useTimes: List<Long>, now: Long, decay: Double = 0.5): Double {
    if (useTimes.isEmpty()) return Double.NEGATIVE_INFINITY
    val sum = useTimes.sumOf { ((now - it).coerceAtLeast(1000L) / 1000.0).pow(-decay) }
    return ln(sum)
}
