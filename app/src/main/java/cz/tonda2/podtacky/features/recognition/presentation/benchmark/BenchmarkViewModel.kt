package cz.tonda2.podtacky.features.recognition.presentation.benchmark

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cz.tonda2.podtacky.features.coaster.data.CoasterRepository
import cz.tonda2.podtacky.features.coaster.domain.Coaster
import cz.tonda2.podtacky.features.recognition.data.BenchmarkConfig
import cz.tonda2.podtacky.features.recognition.data.BenchmarkDataset
import cz.tonda2.podtacky.features.recognition.data.BenchmarkRunner
import cz.tonda2.podtacky.features.recognition.data.BenchmarkState
import cz.tonda2.podtacky.features.recognition.domain.BenchmarkPhoto
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import cz.tonda2.podtacky.features.recognition.domain.QueryCondition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class BenchmarkViewModel(
    private val runner: BenchmarkRunner,
    private val dataset: BenchmarkDataset,
    private val coasterRepository: CoasterRepository
) : ViewModel() {

    private val config = MutableStateFlow(DEFAULT_CONFIG)
    private val photos = MutableStateFlow(BenchmarkPhotos())

    val screenStateStream = combine(config, photos, runner.state) { config, photos, run ->
        BenchmarkScreenState(config, photos, run)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BenchmarkScreenState())

    /** Reloads the photos and the collection, the coasters may have changed meanwhile. */
    fun refresh(assignNext: Boolean = false) {
        viewModelScope.launch {
            val (rows, coasters) = withContext(Dispatchers.IO) {
                val coasters = coasterRepository.getUndeletedCoastersList().first()
                val coastersByKey = BenchmarkDataset.coastersByKey(coasters)
                val rows = dataset.photos().map { photo ->
                    BenchmarkPhotoRow(photo, dataset.file(photo), photo.photoKey?.let { coastersByKey[it] })
                }
                rows to coasters.sortedBy { it.brewery.lowercase() }
            }
            photos.update { current ->
                current.copy(
                    rows = rows,
                    coasters = coasters,
                    path = dataset.directory.absolutePath,
                    assigning = if (assignNext) rows.firstOrNull { it.photo.kind == BenchmarkPhoto.Kind.UNASSIGNED } else null
                )
            }
        }
    }

    fun captureUri(): Uri = dataset.captureUri()

    fun addCaptured() = add(listOf(dataset.captureUri()), deleteCapture = true)

    /** Stores the photos and asks right away which coaster is on them. */
    fun add(sources: List<Uri>, deleteCapture: Boolean = false) {
        viewModelScope.launch {
            photos.update { it.copy(saving = true) }
            sources.forEach { source ->
                try {
                    dataset.add(source)
                } catch (e: Exception) {
                    Log.e(TAG, "Saving $source failed", e)
                }
            }
            if (deleteCapture) dataset.deleteCapture()
            photos.update { it.copy(saving = false) }
            refresh(assignNext = true)
        }
    }

    fun openAssign(row: BenchmarkPhotoRow) {
        photos.update { it.copy(assigning = row) }
    }

    fun closeAssign() {
        photos.update { it.copy(assigning = null) }
    }

    fun selectCondition(condition: QueryCondition) {
        photos.update { it.copy(condition = condition) }
    }

    fun assignCoaster(row: BenchmarkPhotoRow, coaster: Coaster) = assign { dataset.assignCoaster(row.photo, coaster, photos.value.condition) }

    fun assignNegative(row: BenchmarkPhotoRow) = assign { dataset.assignNegative(row.photo) }

    /** After an assignment the next unassigned photo opens, so a batch from the gallery goes one by one. */
    private fun assign(action: () -> Unit) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
            } catch (e: Exception) {
                Log.e(TAG, "Assigning failed", e)
            }
            refresh(assignNext = true)
        }
    }

    fun delete(row: BenchmarkPhotoRow) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { dataset.delete(row.photo) }
            refresh()
        }
    }

    fun toggleMethod(method: FeatureMethod) {
        config.update { current ->
            val methods = if (method in current.methods) current.methods - method else current.methods + method
            current.copy(methods = FeatureMethod.entries.filter { it in methods })
        }
    }

    fun toggleKeypoints(count: Int) {
        config.update { current ->
            val counts = if (count in current.keypointCounts) current.keypointCounts - count else current.keypointCounts + count
            current.copy(keypointCounts = counts.sorted())
        }
    }

    fun toggleRatio(ratio: Float) {
        config.update { current ->
            val ratios = if (ratio in current.ratios) current.ratios - ratio else current.ratios + ratio
            current.copy(ratios = ratios.sorted())
        }
    }

    fun start() = runner.start(config.value)

    fun cancel() = runner.cancel()

    fun shareUri(file: File): Uri = dataset.uriFor(file)

    companion object {
        val RATIOS = listOf(0.5f, 0.6f, 0.7f, 0.75f, 0.8f, 0.85f, 0.9f, 0.95f)
        /** 500 is in the feature database. Twice the keypoints make the search about 4× slower. */
        val KEYPOINT_COUNTS = listOf(100, 250, 500, 1000, 2000)
        val DEFAULT_CONFIG = BenchmarkConfig(
            methods = FeatureMethod.entries,
            keypointCounts = listOf(250, 500, 1000),
            ratios = RATIOS
        )
        private const val TAG = "BenchmarkViewModel"
    }
}

/** A benchmark photo and the coaster on it, null for negatives, unassigned photos and coasters no longer in the collection. */
data class BenchmarkPhotoRow(
    val photo: BenchmarkPhoto,
    val file: File,
    val coaster: Coaster?
)

data class BenchmarkPhotos(
    val rows: List<BenchmarkPhotoRow> = emptyList(),
    /** The collection to pick from, sorted by brewery. */
    val coasters: List<Coaster> = emptyList(),
    /** Photo whose coaster is being picked. */
    val assigning: BenchmarkPhotoRow? = null,
    /** Condition for the next assignment, stays selected for the following photos. */
    val condition: QueryCondition = QueryCondition.OTHER,
    val path: String = "",
    val saving: Boolean = false
) {
    private val queries = rows.filter { it.photo.kind == BenchmarkPhoto.Kind.QUERY }

    val queryCount: Int = queries.count { it.coaster != null }
    val coasterCount: Int = queries.mapNotNull { it.coaster?.coasterId }.distinct().size
    val negativeCount: Int = rows.count { it.photo.isNegative }
    val unassignedCount: Int = rows.count { it.photo.kind == BenchmarkPhoto.Kind.UNASSIGNED }
    /** Photos of coasters that are no longer in the collection, the benchmark skips them. */
    val missingCount: Int = queries.count { it.coaster == null }
}

data class BenchmarkScreenState(
    val config: BenchmarkConfig = BenchmarkViewModel.DEFAULT_CONFIG,
    val photos: BenchmarkPhotos = BenchmarkPhotos(),
    val run: BenchmarkState = BenchmarkState()
)
