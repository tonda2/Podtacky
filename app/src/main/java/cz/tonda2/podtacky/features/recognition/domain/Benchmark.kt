package cz.tonda2.podtacky.features.recognition.domain

/** How a benchmark query photo was taken, optional. */
enum class QueryCondition(val token: String) {
    /** Not specified. */
    OTHER("other"),
    /** From the front, different light than the collection photo. */
    FRONT("front"),
    /** Tilted by about 40°. */
    TILT("tilt"),
    /** In hand or on a busy background. */
    CLUTTER("clutter"),
    /** From the front in dim light, without flash. */
    DARK("dark")
}

/**
 * What a benchmark photo shows, read from its file name:
 *  - `q_<condition>_<time>_<photo key>.jpg` – a coaster from the collection, the key is the file name of its front (or back) photo
 *  - `neg_<time>.jpg` – a coaster that is not in the collection
 *  - `new_<time>.jpg` – not assigned yet, the benchmark skips it
 * The coaster uid can't be used, editing a coaster creates a new one with the same photos.
 * The time is when the photo was added, it keeps the names unique.
 */
data class BenchmarkPhoto(
    val fileName: String,
    val kind: Kind,
    val time: Long,
    /** Only for queries. */
    val condition: QueryCondition? = null,
    /** Only for queries. */
    val photoKey: String? = null
) {
    enum class Kind { QUERY, NEGATIVE, UNASSIGNED }

    val isNegative: Boolean
        get() = kind == Kind.NEGATIVE

    companion object {
        fun queryFileName(condition: QueryCondition, time: Long, photoKey: String) = "q_${condition.token}_${time}_$photoKey.jpg"

        fun negativeFileName(time: Long) = "neg_$time.jpg"

        fun unassignedFileName(time: Long) = "new_$time.jpg"

        /** Null for files that are not benchmark photos. */
        fun parse(fileName: String): BenchmarkPhoto? {
            if (!fileName.endsWith(".jpg")) return null
            val parts = fileName.removeSuffix(".jpg").split('_', limit = 4)
            return when {
                parts.size == 2 && parts[0] == "neg" -> {
                    BenchmarkPhoto(fileName, Kind.NEGATIVE, parts[1].toLongOrNull() ?: return null)
                }
                parts.size == 2 && parts[0] == "new" -> {
                    BenchmarkPhoto(fileName, Kind.UNASSIGNED, parts[1].toLongOrNull() ?: return null)
                }
                parts.size == 4 && parts[0] == "q" -> BenchmarkPhoto(
                    fileName = fileName,
                    kind = Kind.QUERY,
                    time = parts[2].toLongOrNull() ?: return null,
                    condition = QueryCondition.entries.find { it.token == parts[1] } ?: return null,
                    photoKey = parts[3].takeIf { it.isNotEmpty() } ?: return null
                )
                else -> null
            }
        }

        /** Key of a collection photo from the last segment of its uri: JPEG_1712_345.jpg → JPEG_1712_345. */
        fun photoKey(lastPathSegment: String?): String? {
            val name = lastPathSegment?.substringBeforeLast('.') ?: return null
            return name.replace(Regex("[^A-Za-z0-9_-]"), "-").takeIf { it.isNotEmpty() }
        }
    }
}

/** Result of one benchmark photo for one method and ratio. */
data class QueryResult(
    val method: FeatureMethod,
    /** Most keypoints extracted from each photo, the query and the collection alike. */
    val maxKeypoints: Int,
    val ratio: Float,
    val photo: BenchmarkPhoto,
    /** Coaster that is on the photo, null for negatives. */
    val expectedCoaster: Long?,
    /** Score of the expected coaster, 0 if it didn't match at all. */
    val expectedScore: Int,
    /** Rank of the expected coaster, 1 is the best. Null if it didn't match at all, and for negatives. */
    val rank: Int?,
    val topCoaster: Long?,
    val topScore: Int,
    /** Best score of a coaster that is not on the photo, for negatives the same as [topScore]. */
    val bestWrongScore: Int,
    val queryKeypoints: Int,
    val extractMs: Long,
    val searchMs: Long
)

/** Summary of all benchmark photos for one method, number of keypoints and ratio. */
data class ConfigSummary(
    val method: FeatureMethod,
    val maxKeypoints: Int,
    val ratio: Float,
    val queries: Int,
    val hitAt1: Double,
    val hitAt5: Double,
    val hitAt10: Double,
    /** Mean reciprocal rank, a coaster that didn't match counts as 0. */
    val mrr: Double,
    val negatives: Int,
    val medianExpectedScore: Double?,
    val medianNegativeTopScore: Double?,
    /** Keypoints the detector actually found, can be fewer than [maxKeypoints]. */
    val medianQueryKeypoints: Double,
    val medianExtractMs: Double,
    val medianSearchMs: Double
)

object BenchmarkMetrics {

    /**
     * Rank of the [expected] coaster among coaster [scores], 1 is the best.
     * Coasters with the same score are counted as better, so a tie is never a hit. Null if the expected coaster has no match.
     */
    fun rankOf(expected: Long, scores: Map<Long, Int>): Int? {
        val score = scores[expected] ?: 0
        if (score == 0) return null
        return 1 + scores.count { (coaster, other) -> coaster != expected && other >= score }
    }

    fun summarize(results: List<QueryResult>): List<ConfigSummary> {
        return results.groupBy { Triple(it.method, it.maxKeypoints, it.ratio) }.map { (config, group) ->
            val positives = group.filter { !it.photo.isNegative }
            val negatives = group.filter { it.photo.isNegative }
            ConfigSummary(
                method = config.first,
                maxKeypoints = config.second,
                ratio = config.third,
                queries = positives.size,
                hitAt1 = hitRate(positives, 1),
                hitAt5 = hitRate(positives, 5),
                hitAt10 = hitRate(positives, 10),
                mrr = if (positives.isEmpty()) 0.0 else positives.sumOf { r -> r.rank?.let { 1.0 / it } ?: 0.0 } / positives.size,
                negatives = negatives.size,
                medianExpectedScore = median(positives.map { it.expectedScore.toDouble() }),
                medianNegativeTopScore = median(negatives.map { it.topScore.toDouble() }),
                medianQueryKeypoints = median(group.map { it.queryKeypoints.toDouble() }) ?: 0.0,
                medianExtractMs = median(group.map { it.extractMs.toDouble() }) ?: 0.0,
                medianSearchMs = median(group.map { it.searchMs.toDouble() }) ?: 0.0
            )
        }
    }

    private fun hitRate(positives: List<QueryResult>, k: Int): Double {
        if (positives.isEmpty()) return 0.0
        return positives.count { r -> r.rank?.let { it <= k } ?: false }.toDouble() / positives.size
    }

    fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2
    }
}
