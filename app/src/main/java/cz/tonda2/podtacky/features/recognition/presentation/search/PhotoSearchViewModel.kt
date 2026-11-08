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
import cz.tonda2.podtacky.features.recognition.domain.ByteDescriptors
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import cz.tonda2.podtacky.features.recognition.domain.toFloatArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.sqrt

class PhotoSearchViewModel(
    savedStateHandle: SavedStateHandle,
    application: Application,
    private val extractor: FeatureExtractor,
    private val featureDao: FeatureDao
    ) : AndroidViewModel(application) {

    companion object {
        const val LOWE_RATIO = 0.8f
    }

    private val photoUri: Uri = savedStateHandle.get<String>(Screen.PhotoSearchScreen.URI)?.toUri() ?: Uri.EMPTY
    private val method: FeatureMethod = FeatureMethod.valueOf(savedStateHandle.get<String>(Screen.PhotoSearchScreen.METHOD) ?: FeatureMethod.SIFT.name)

    private val _screenStateStream = MutableStateFlow(PhotoSearchScreenState(photoUri = photoUri))
    val screenStateStream = _screenStateStream.asStateFlow()

    init {
        // Extraction and comparing are heavy, so they run off the main thread
        viewModelScope.launch(Dispatchers.Default) {
            val results = when (method) {
                FeatureMethod.SIFT, FeatureMethod.KAZE -> searchEuclidean()
                FeatureMethod.AKAZE, FeatureMethod.BRISK, FeatureMethod.ORB -> searchHamming()
            }
            _screenStateStream.update {
                it.copy(results = results, loading = false)
            }
        }
    }

    private suspend fun searchEuclidean(): Map<Uri, Int> {
        val queryFeatures = extractor.extract(photoUri, method)
        val queryDescriptors = queryFeatures.descriptors.toFloatArray()

        val existingPhotos = featureDao.getPhotos(method)
        val results = mutableMapOf<Uri, Int>()

        existingPhotos.forEach { existingUri ->
            val photoDescriptor = featureDao.get(existingUri, method)?.toDomain()?.descriptors?.toFloatArray() ?: return@forEach
            if (photoDescriptor.size < 2) return@forEach

            queryDescriptors.forEach { queryDesc ->
                val distances = photoDescriptor.map { refDesc -> compareFloatDescriptors(queryDesc, refDesc) }.sorted()

                val isLoweCouple = distances[0] < LOWE_RATIO * distances[1]
                if (isLoweCouple) results[existingUri.toUri()] = (results[existingUri.toUri()] ?: 0) + 1
            }
        }

        return results.toList().sortedByDescending { it.second }.toMap()
    }

    /**
     * Euclidean distance for SIFT and KAZE.
     */
    private fun compareFloatDescriptors(query: FloatArray, reference: FloatArray): Float {
        var sum = 0f
        for (i in query.indices) {
            val diff = query[i] - reference[i]
            sum += diff * diff
        }
        return sqrt(sum)
    }

    private suspend fun searchHamming(): Map<Uri, Int> {
        val queryFeatures = extractor.extract(photoUri, method)
        val queryDescriptors = (queryFeatures.descriptors as ByteDescriptors).data

        val existingPhotos = featureDao.getPhotos(method)
        val results = mutableMapOf<Uri, Int>()

        existingPhotos.forEach { existingUri ->
            val photoDescriptor = (featureDao.get(existingUri, method)?.toDomain()?.descriptors as? ByteDescriptors)?.data ?: return@forEach
            if (photoDescriptor.size < 2) return@forEach

            queryDescriptors.forEach { queryDesc ->
                val distances = photoDescriptor.map { refDesc -> compareByteDescriptors(queryDesc, refDesc) }.sorted()

                val isLoweCouple = distances[0] < LOWE_RATIO * distances[1]
                if (isLoweCouple) results[existingUri.toUri()] = (results[existingUri.toUri()] ?: 0) + 1
            }
        }

        return results.toList().sortedByDescending { it.second }.toMap()
    }

    /**
     * Hamming distance for AKAZE, BRISK and ORB: the number of bits that differ.
     */
    private fun compareByteDescriptors(query: ByteArray, reference: ByteArray): Int {
        var distance = 0
        for (i in query.indices) {
            // XOR gives 1 if bits differ
            distance += Integer.bitCount((query[i].toInt() xor reference[i].toInt()) and 0xFF)
        }
        return distance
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
    val results: Map<Uri, Int> = emptyMap(),
    val loading: Boolean = true
)
