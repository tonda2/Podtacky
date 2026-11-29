package cz.tonda2.podtacky.features.recognition.data

import android.content.Context
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import cz.tonda2.podtacky.features.recognition.domain.SearchConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet

/** Parameters of the search by photo, set on the debug settings screen and kept between app starts. */
class SearchSettings(context: Context) {

    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(load())
    val config: StateFlow<SearchConfig> = _config.asStateFlow()

    fun update(transform: (SearchConfig) -> SearchConfig) {
        val config = _config.updateAndGet(transform)
        preferences.edit()
            .putString(METHOD, config.method.name)
            .putFloat(RATIO, config.ratio)
            .putInt(K, config.k)
            .putInt(THRESHOLD, config.threshold)
            .apply()
    }

    fun reset() = update { SearchConfig() }

    private fun load(): SearchConfig {
        val default = SearchConfig()
        val method = preferences.getString(METHOD, null)
        return SearchConfig(
            method = FeatureMethod.entries.firstOrNull { it.name == method } ?: default.method,
            ratio = preferences.getFloat(RATIO, default.ratio),
            k = preferences.getInt(K, default.k),
            threshold = preferences.getInt(THRESHOLD, default.threshold)
        )
    }

    private companion object {
        const val PREFERENCES = "search_settings"
        const val METHOD = "method"
        const val RATIO = "ratio"
        const val K = "k"
        const val THRESHOLD = "threshold"
    }
}
