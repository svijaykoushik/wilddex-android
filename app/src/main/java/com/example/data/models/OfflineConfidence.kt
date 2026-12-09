package com.example.data.models

import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

enum class OfflineConfidenceTier(val badgeLabel: String) {
    LOW("Low Confidence"),
    ACCEPTED("Moderate Match"),
    HIGH("High Confidence")
}

data class OfflineConfidenceEvaluation(
    val score: Double,
    val tier: OfflineConfidenceTier,
    val formattedPercent: String
)

object OfflineConfidencePolicy {
    const val ACCEPTED_MIN_SCORE = 0.50
    const val HIGH_MIN_SCORE = 0.75

    fun evaluate(rawScore: Double): OfflineConfidenceEvaluation {
        val clamped = rawScore.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.0
        val tier = when {
            clamped < ACCEPTED_MIN_SCORE -> OfflineConfidenceTier.LOW
            clamped <= HIGH_MIN_SCORE -> OfflineConfidenceTier.ACCEPTED
            else -> OfflineConfidenceTier.HIGH
        }
        return OfflineConfidenceEvaluation(
            score = clamped,
            tier = tier,
            formattedPercent = formatPercentForScore(clamped, tier)
        )
    }

    fun evaluate(rawScore: Float): OfflineConfidenceEvaluation = evaluate(rawScore.toDouble())

    fun isAccepted(rawScore: Float): Boolean =
        rawScore.isFinite() && rawScore.toDouble() >= ACCEPTED_MIN_SCORE

    private fun formatPercentForScore(score: Double, tier: OfflineConfidenceTier): String {
        val pctTimes100 = score * 100.0
        val roundedInt = pctTimes100.roundToInt()
        return when {
            tier == OfflineConfidenceTier.LOW && roundedInt >= 50 -> {
                val truncatedTenth = floor(pctTimes100 * 10.0) / 10.0
                if (truncatedTenth >= 50.0) "49.9%"
                else String.format(Locale.US, "%.1f%%", truncatedTenth)
            }
            tier == OfflineConfidenceTier.HIGH && roundedInt <= 75 -> {
                val formatted = String.format(Locale.US, "%.1f%%", pctTimes100)
                if (formatted == "75.0%") "75.1%" else formatted
            }
            tier == OfflineConfidenceTier.ACCEPTED && roundedInt < 50 -> "50%"
            tier == OfflineConfidenceTier.ACCEPTED && roundedInt > 75 -> "75%"
            else -> "$roundedInt%"
        }
    }
}
