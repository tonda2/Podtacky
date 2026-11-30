package cz.tonda2.podtacky.features.recognition.presentation.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cz.tonda2.podtacky.features.recognition.data.FeatureDao
import cz.tonda2.podtacky.features.recognition.data.FeatureIndexer
import cz.tonda2.podtacky.features.recognition.data.MethodStats
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class FeatureStatsViewModel(
    featureIndexer: FeatureIndexer,
    featureDao: FeatureDao
) : ViewModel() {

    val screenStateStream = combine(featureIndexer.collectionPhotos(), featureDao.getStats()) { photos, stats ->
        FeatureStatsState(
            totalPhotos = photos.size,
            methods = FeatureMethod.entries.map { method ->
                stats.find { it.method == method } ?: MethodStats(method, photos = 0, bytes = 0)
            }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FeatureStatsState())
}

data class FeatureStatsState(
    val totalPhotos: Int = 0,
    val methods: List<MethodStats> = emptyList()
)
