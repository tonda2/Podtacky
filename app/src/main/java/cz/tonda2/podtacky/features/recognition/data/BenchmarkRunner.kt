package cz.tonda2.podtacky.features.recognition.data

import android.os.Build
import android.util.Log
import androidx.core.net.toUri
import cz.tonda2.podtacky.features.coaster.data.CoasterRepository
import cz.tonda2.podtacky.features.coaster.domain.Coaster
import cz.tonda2.podtacky.features.recognition.domain.BenchmarkMetrics
import cz.tonda2.podtacky.features.recognition.domain.BenchmarkPhoto
import cz.tonda2.podtacky.features.recognition.domain.ConfigSummary
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import cz.tonda2.podtacky.features.recognition.domain.QueryResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.coroutineContext

/**
 * What to measure: every method with every number of keypoints and every ratio.
 * Ratios cost nothing extra, they reuse the same nearest neighbours.
 */
data class BenchmarkConfig(
    val methods: List<FeatureMethod>,
    /**
     * Most keypoints per photo. [FeatureExtractor.MAX_KEYPOINTS] is read from the feature database,
     * for the other counts the whole collection is extracted again.
     */
    val keypointCounts: List<Int>,
    val ratios: List<Float>
)

/** One method with one number of keypoints. */
private data class BenchmarkStep(val method: FeatureMethod, val maxKeypoints: Int)

data class BenchmarkProgress(
    val method: FeatureMethod,
    val maxKeypoints: Int,
    /** 1-based index of the (method, keypoints) step. */
    val step: Int,
    val stepCount: Int,
    val loadingCollection: Boolean,
    val photosDone: Int,
    val photoCount: Int,
    /** 0–1 of the estimated total time. */
    val fraction: Float,
    val elapsedMs: Long,
    /** Null until the first photo is measured. */
    val remainingMs: Long?
)

data class BenchmarkState(
    val running: Boolean = false,
    val progress: BenchmarkProgress? = null,
    val summaries: List<ConfigSummary> = emptyList(),
    val resultFiles: List<File> = emptyList(),
    /** Photos of coasters that are no longer in the collection, or that failed to load. */
    val skipped: List<String> = emptyList(),
    /** Methods whose features the indexer hasn't computed for the whole collection yet. */
    val warnings: List<String> = emptyList(),
    val cancelled: Boolean = false,
    val error: String? = null
)

/**
 * Runs the benchmark photos against the collection and writes the results to CSV.
 * Lives as long as the app, so the run continues when the user leaves the screen.
 */
class BenchmarkRunner(
    private val dataset: BenchmarkDataset,
    private val engine: PhotoSearchEngine,
    private val extractor: FeatureExtractor,
    private val coasterRepository: CoasterRepository
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    private val _state = MutableStateFlow(BenchmarkState())
    val state = _state.asStateFlow()

    fun start(config: BenchmarkConfig) {
        if (job?.isActive == true) return
        _state.value = BenchmarkState(running = true)
        job = scope.launch {
            try {
                run(config)
            } catch (e: CancellationException) {
                _state.update { it.copy(running = false, progress = null, cancelled = true) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Benchmark failed", e)
                _state.update { it.copy(running = false, progress = null, error = e.toString()) }
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    private suspend fun run(config: BenchmarkConfig) {
        val startTime = System.nanoTime()
        val coasters = coasterRepository.getUndeletedCoastersList().first()
        val coastersByKey = BenchmarkDataset.coastersByKey(coasters)
        val collectionPhotos = coasters.sumOf { coaster -> listOf(coaster.frontUri, coaster.backUri).count { it.toString().isNotEmpty() } }
        val (photos, missing) = dataset.photos()
            .filter { it.kind != BenchmarkPhoto.Kind.UNASSIGNED }
            .partition { it.isNegative || it.photoKey in coastersByKey }
        check(photos.isNotEmpty()) { "No benchmark photos of coasters in the collection" }
        val skipped = missing.map { it.fileName }.toMutableList()
        _state.update { it.copy(skipped = skipped.toList()) }

        val name = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val queriesFile = File(dataset.resultsDirectory, "benchmark_${name}_queries.csv")
        val summaryFile = File(dataset.resultsDirectory, "benchmark_${name}_summary.csv")
        val results = mutableListOf<QueryResult>()
        val steps = config.methods.flatMap { method -> config.keypointCounts.map { BenchmarkStep(method, it) } }
        val timer = RemainingTime(steps, photos.size)
        // Shown right away, a cancelled run keeps the rows measured so far
        _state.update { it.copy(resultFiles = listOf(queriesFile)) }

        queriesFile.bufferedWriter().use { writer ->
            writer.appendLine(QUERY_HEADER)
            steps.forEachIndexed { stepIndex, step ->
                fun report(loading: Boolean, done: Int) {
                    val elapsed = (System.nanoTime() - startTime) / NANOS_IN_MS
                    val remaining = timer.remainingMs()
                    _state.update {
                        it.copy(
                            progress = BenchmarkProgress(
                                method = step.method,
                                maxKeypoints = step.maxKeypoints,
                                step = stepIndex + 1,
                                stepCount = steps.size,
                                loadingCollection = loading,
                                photosDone = done,
                                photoCount = photos.size,
                                fraction = remaining?.let { elapsed.toFloat() / (elapsed + it) }
                                    ?: (stepIndex * photos.size + done).toFloat() / (steps.size * photos.size),
                                elapsedMs = elapsed,
                                remainingMs = remaining
                            )
                        )
                    }
                }

                report(loading = true, done = 0)
                val collection = if (step.maxKeypoints == FeatureExtractor.MAX_KEYPOINTS) {
                    engine.loadCollection(step.method)
                } else {
                    engine.extractCollection(step.method, step.maxKeypoints)
                }
                val breweries = collection.associate { it.coaster.coasterId to it.coaster.brewery }
                val collectionKeypoints = collection.map { it.features.count }.average().takeIf { !it.isNaN() } ?: 0.0
                if (collection.size < collectionPhotos) {
                    val warning = "${step.method} ${step.maxKeypoints}: ${collection.size}/$collectionPhotos"
                    _state.update { it.copy(warnings = it.warnings + warning) }
                }

                photos.forEachIndexed { index, photo ->
                    coroutineContext.ensureActive()
                    report(loading = false, done = index)
                    val photoStart = System.nanoTime()
                    val photoResults = try {
                        evaluate(photo, step, config.ratios, collection, coastersByKey)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        Log.e(TAG, "$step failed for ${photo.fileName}", e)
                        skipped += "${photo.fileName} (${step.method} ${step.maxKeypoints})"
                        _state.update { it.copy(skipped = skipped.toList()) }
                        emptyList()
                    }
                    timer.measured(step, (System.nanoTime() - photoStart) / NANOS_IN_MS)

                    photoResults.forEach { writer.appendLine(it.toCsv(breweries, collection.size, collectionKeypoints)) }
                    writer.flush()
                    results += photoResults
                }
                report(loading = false, done = photos.size)
            }
        }

        val summaries = BenchmarkMetrics.summarize(results)
        summaryFile.bufferedWriter().use { writer ->
            writer.appendLine(SUMMARY_HEADER)
            summaries.forEach { writer.appendLine(it.toCsv()) }
        }
        _state.update {
            it.copy(running = false, progress = null, summaries = summaries, resultFiles = listOf(summaryFile, queriesFile))
        }
    }

    /** One extraction and one comparison with the collection, then the ratio test with every ratio. */
    private suspend fun evaluate(
        photo: BenchmarkPhoto,
        step: BenchmarkStep,
        ratios: List<Float>,
        collection: List<CollectionPhoto>,
        coastersByKey: Map<String, Coaster>
    ): List<QueryResult> {
        val extractStart = System.nanoTime()
        val query = extractor.extract(dataset.file(photo).toUri(), step.method, maxKeypoints = step.maxKeypoints)
        val searchStart = System.nanoTime()
        val counts = engine.countMatches(query, collection, step.method, ratios)
        val searchEnd = System.nanoTime()

        val expected = photo.photoKey?.let { coastersByKey[it]?.coasterId }
        return ratios.mapIndexed { r, ratio ->
            val scores = counts.map { it[r] }
            val coasterScores = engine.bestPerCoaster(collection, scores).associate { it.coaster.coasterId to it.score }
            val top = coasterScores.maxByOrNull { it.value }
            QueryResult(
                method = step.method,
                maxKeypoints = step.maxKeypoints,
                ratio = ratio,
                photo = photo,
                expectedCoaster = expected,
                expectedScore = expected?.let { coasterScores[it] } ?: 0,
                rank = expected?.let { BenchmarkMetrics.rankOf(it, coasterScores) },
                topCoaster = top?.key,
                topScore = top?.value ?: 0,
                bestWrongScore = coasterScores.filterKeys { it != expected }.values.maxOrNull() ?: 0,
                queryKeypoints = query.count,
                extractMs = (searchStart - extractStart) / NANOS_IN_MS,
                searchMs = (searchEnd - searchStart) / NANOS_IN_MS
            )
        }
    }

    /**
     * Remaining time from the measured time per photo of each step. Steps that haven't run yet are estimated
     * from the measured ones by [cost], which is only a rough guess. Extracting the collection isn't counted.
     */
    private class RemainingTime(private val steps: List<BenchmarkStep>, private val photoCount: Int) {
        private val totalMs = HashMap<BenchmarkStep, Long>()
        private val done = HashMap<BenchmarkStep, Int>()

        fun measured(step: BenchmarkStep, ms: Long) {
            totalMs[step] = (totalMs[step] ?: 0) + ms
            done[step] = (done[step] ?: 0) + 1
        }

        fun remainingMs(): Long? {
            if (done.isEmpty()) return null
            val perPhoto = done.keys.associateWith { totalMs.getValue(it).toDouble() / done.getValue(it) }
            val perCostUnit = perPhoto.entries.map { it.value / cost(it.key) }.average()
            return steps.sumOf { step ->
                val remaining = photoCount - (done[step] ?: 0)
                remaining * (perPhoto[step] ?: (perCostUnit * cost(step)))
            }.toLong()
        }

        /** Every query keypoint is compared with every keypoint of every photo, so twice the keypoints take 4× as long. */
        private fun cost(step: BenchmarkStep): Double {
            val keypoints = step.maxKeypoints.toDouble() / FeatureExtractor.MAX_KEYPOINTS
            return RELATIVE_COST.getValue(step.method) * keypoints * keypoints
        }
    }

    private fun QueryResult.toCsv(breweries: Map<Long, String>, collectionSize: Int, collectionKeypoints: Double): String {
        return listOf(
            method.name,
            maxKeypoints.toString(),
            ratio.toString(),
            photo.fileName,
            if (photo.isNegative) "negative" else "positive",
            photo.condition?.token ?: "",
            expectedCoaster?.toString() ?: "",
            expectedCoaster?.let { breweries[it] } ?: "",
            expectedScore.toString(),
            rank?.toString() ?: "",
            topCoaster?.toString() ?: "",
            topCoaster?.let { breweries[it] } ?: "",
            topScore.toString(),
            bestWrongScore.toString(),
            queryKeypoints.toString(),
            collectionSize.toString(),
            String.format(Locale.US, "%.1f", collectionKeypoints),
            extractMs.toString(),
            searchMs.toString(),
            DEVICE
        ).joinToString(",") { it.csvEscaped() }
    }

    private fun ConfigSummary.toCsv(): String = listOf(
        method.name,
        maxKeypoints.toString(),
        ratio.toString(),
        queries.toString(),
        hitAt1.toString(),
        hitAt5.toString(),
        hitAt10.toString(),
        mrr.toString(),
        negatives.toString(),
        medianExpectedScore?.toString() ?: "",
        medianNegativeTopScore?.toString() ?: "",
        medianQueryKeypoints.toString(),
        medianExtractMs.toString(),
        medianSearchMs.toString(),
        DEVICE
    ).joinToString(",") { it.csvEscaped() }

    private fun String.csvEscaped(): String =
        if (any { it == ',' || it == '"' || it == '\n' }) "\"" + replace("\"", "\"\"") + "\"" else this

    private companion object {
        const val TAG = "BenchmarkRunner"
        const val NANOS_IN_MS = 1_000_000L
        val DEVICE = "${Build.MANUFACTURER} ${Build.MODEL}"

        /** Rough cost of one photo relative to ORB: descriptor length and extraction speed. */
        val RELATIVE_COST = mapOf(
            FeatureMethod.SIFT to 4.0,
            FeatureMethod.KAZE to 3.0,
            FeatureMethod.AKAZE to 2.0,
            FeatureMethod.BRISK to 2.0,
            FeatureMethod.ORB to 1.0
        )

        const val QUERY_HEADER = "method,max_keypoints,ratio,photo,kind,condition,expected_coaster,expected_brewery,expected_score,rank," +
            "top_coaster,top_brewery,top_score,best_wrong_score,query_keypoints,collection_photos,collection_keypoints," +
            "extract_ms,search_ms,device"
        const val SUMMARY_HEADER = "method,max_keypoints,ratio,queries,hit_at_1,hit_at_5,hit_at_10,mrr,negatives," +
            "median_expected_score,median_negative_top_score,median_query_keypoints,median_extract_ms,median_search_ms,device"
    }
}
