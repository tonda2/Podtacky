package cz.tonda2.podtacky.features.recognition.presentation.search

import android.app.Application
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import cz.tonda2.podtacky.core.presentation.Screen
import cz.tonda2.podtacky.features.recognition.data.FeatureDao
import cz.tonda2.podtacky.features.recognition.data.FeatureExtractor
import cz.tonda2.podtacky.features.recognition.data.toDomain
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import cz.tonda2.podtacky.features.recognition.domain.toFloatArray
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.pow
import kotlin.math.sqrt

class PhotoSearchViewModel(
    savedStateHandle: SavedStateHandle,
    application: Application,
    private val extractor: FeatureExtractor,
    private val featureDao: FeatureDao
    ) : AndroidViewModel(application) {

    private val photoUri: Uri = savedStateHandle.get<String>(Screen.PhotoSearchScreen.URI)?.toUri() ?: Uri.EMPTY
    private val method: FeatureMethod = FeatureMethod.valueOf(savedStateHandle.get<String>(Screen.PhotoSearchScreen.METHOD) ?: FeatureMethod.SIFT.name)

    // Search isn't implemented yet, so the results stay empty
    private val _screenStateStream = MutableStateFlow(PhotoSearchScreenState(photoUri = photoUri))
    val screenStateStream = _screenStateStream.asStateFlow()

    init {
        viewModelScope.launch {
            _screenStateStream.update {
                it.copy(results = searchEuclidean())
            }
        }
    }

    private suspend fun searchEuclidean(): Map<Uri, Float> {
        val queryFeatures = extractor.extract(photoUri, method)
        val queryDescriptors = queryFeatures.descriptors.toFloatArray()

        val existingPhotos = featureDao.getPhotos(method)
        val results = mutableMapOf<Uri, Float>()

        queryDescriptors.forEach { queryDesc ->
            existingPhotos.forEach { photoUri ->
                val photoDescriptor = featureDao.get(photoUri, method)?.toDomain()?.descriptors?.toFloatArray()

                val distances = photoDescriptor?.map { refDesc -> compareDescriptors(queryDesc, refDesc) }
                val score = distances?.sum()

                if (score != null) {
                    results[photoUri.toUri()] = (results[photoUri.toUri()] ?: 0.0f) + score
                }
            }
        }

        return results.toList().sortedBy { it.second }.toMap()
    }

    private fun compareDescriptors(query: FloatArray, reference: FloatArray): Float {
        val diff = FloatArray(query.size) { i -> (query[i] - reference[i]).pow(2) }.sum()
        return sqrt(diff)
    }

    override fun onCleared() {
        // The photo is only needed for this search
        if (photoUri != Uri.EMPTY) {
            getApplication<Application>().contentResolver.delete(photoUri, null, null)
        }
    }
}

data class PhotoSearchScreenState(
    val photoUri: Uri = Uri.EMPTY,
    val results: Map<Uri, Float> = emptyMap()
)
