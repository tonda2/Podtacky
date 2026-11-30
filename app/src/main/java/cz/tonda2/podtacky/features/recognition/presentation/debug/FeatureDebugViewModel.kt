package cz.tonda2.podtacky.features.recognition.presentation.debug

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cz.tonda2.podtacky.R
import cz.tonda2.podtacky.core.presentation.Screen
import cz.tonda2.podtacky.features.coaster.data.CoasterRepository
import cz.tonda2.podtacky.features.coaster.domain.Coaster
import cz.tonda2.podtacky.features.recognition.data.FeatureDao
import cz.tonda2.podtacky.features.recognition.data.FeatureExtractor
import cz.tonda2.podtacky.features.recognition.data.toDomain
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import cz.tonda2.podtacky.features.recognition.domain.ImageFeatures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FeatureDebugViewModel(
    savedStateHandle: SavedStateHandle,
    private val coasterRepository: CoasterRepository,
    private val featureExtractor: FeatureExtractor,
    private val featureDao: FeatureDao
) : ViewModel() {

    private val id: Long = savedStateHandle[Screen.FeatureDebugScreen.ID] ?: -1L

    private val _screenStateStream = MutableStateFlow(FeatureDebugScreenState())
    val screenStateStream = _screenStateStream.asStateFlow()

    private var coaster: Coaster? = null
    private var analysisJob: Job? = null

    init {
        viewModelScope.launch {
            coaster = coasterRepository.getCoasterById(id.toString())
            _screenStateStream.update { it.copy(title = coaster?.brewery ?: "") }
            analyze()
        }
    }

    fun selectMethod(method: FeatureMethod) {
        _screenStateStream.update { it.copy(method = method) }
        analyze()
    }

    fun selectSide(side: PhotoSide) {
        _screenStateStream.update { it.copy(side = side) }
        analyze()
    }

    private fun analyze() {
        analysisJob?.cancel()

        val state = _screenStateStream.value
        val uri = when (state.side) {
            PhotoSide.FRONT -> coaster?.frontUri
            PhotoSide.BACK -> coaster?.backUri
        }
        if (uri == null || uri == Uri.EMPTY) {
            _screenStateStream.update { it.copy(loading = false, noPhoto = true, analysis = null, error = null) }
            return
        }

        _screenStateStream.update { it.copy(loading = true, noPhoto = false) }
        analysisJob = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching { analyze(uri, state.method) }
            }
            _screenStateStream.update { current ->
                result.fold(
                    onSuccess = { current.copy(loading = false, analysis = it, notComputed = it == null, error = null) },
                    onFailure = { current.copy(loading = false, analysis = null, error = it.toString()) }
                )
            }
        }
    }

    /** Draws the features stored in the database, null if the indexer hasn't computed them yet. */
    private suspend fun analyze(uri: Uri, method: FeatureMethod): FeatureAnalysis? {
        val features = featureDao.get(uri.toString(), method)?.toDomain() ?: return null
        // Loaded the same way as for the extraction, so the stored coordinates fit the image
        val bitmap = featureExtractor.loadBitmap(uri)
        return FeatureAnalysis(drawKeypoints(bitmap, features), features.count)
    }

    private fun drawKeypoints(source: Bitmap, features: ImageFeatures): Bitmap {
        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = KEYPOINT_COLOR
        }
        val canvas = Canvas(result)
        for (i in 0 until features.count) {
            canvas.drawCircle(features.xs[i], features.ys[i], 4f, paint)
        }
        return result
    }

    private companion object {
        const val KEYPOINT_COLOR = 0xFF00E676.toInt()
    }
}

enum class PhotoSide(@StringRes val label: Int) {
    FRONT(R.string.features_side_front),
    BACK(R.string.features_side_back)
}

data class FeatureAnalysis(
    val image: Bitmap,
    val keypointCount: Int
)

data class FeatureDebugScreenState(
    val title: String = "",
    val method: FeatureMethod = FeatureMethod.SIFT,
    val side: PhotoSide = PhotoSide.FRONT,
    val loading: Boolean = true,
    val noPhoto: Boolean = false,
    val notComputed: Boolean = false,
    val analysis: FeatureAnalysis? = null,
    val error: String? = null
)
