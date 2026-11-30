package cz.tonda2.podtacky.features.recognition.presentation.settings

import androidx.lifecycle.ViewModel
import cz.tonda2.podtacky.features.recognition.data.SearchSettings
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import kotlin.math.roundToInt

class SearchSettingsViewModel(private val settings: SearchSettings) : ViewModel() {

    val config = settings.config

    fun selectMethod(method: FeatureMethod) = settings.update { it.copy(method = method) }

    /** Snapped to [RATIO_STEP], the slider can report values in between. */
    fun setRatio(ratio: Float) {
        val snapped = (ratio / RATIO_STEP).roundToInt() * RATIO_STEP
        settings.update { it.copy(ratio = snapped.coerceIn(MIN_RATIO, MAX_RATIO)) }
    }

    fun setK(k: Float) = settings.update { it.copy(k = k.roundToInt().coerceIn(MIN_K, MAX_K)) }

    fun setThreshold(threshold: Float) = settings.update {
        it.copy(threshold = threshold.roundToInt().coerceIn(MIN_THRESHOLD, MAX_THRESHOLD))
    }

    fun reset() = settings.reset()

    companion object {
        const val MIN_RATIO = 0.5f
        const val MAX_RATIO = 0.95f
        const val RATIO_STEP = 0.05f
        /** Ticks between the ends of the slider: 0.55, 0.6, …, 0.9. */
        const val RATIO_STEPS = 8
        const val MIN_K = 1
        const val MAX_K = 30
        const val MIN_THRESHOLD = 0
        const val MAX_THRESHOLD = 50
    }
}
