package cz.tonda2.podtacky.features.recognition.data

import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import cz.tonda2.podtacky.features.coaster.data.CoasterRepository
import cz.tonda2.podtacky.features.coaster.domain.Coaster
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import cz.tonda2.podtacky.features.recognition.domain.ImageFeatures
import cz.tonda2.podtacky.features.recognition.domain.PhotoMatcher
import cz.tonda2.podtacky.features.recognition.domain.SearchConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** One photo of a coaster in the collection, with its features for one method. */
class CollectionPhoto(
    val photo: String,
    val coaster: Coaster,
    val features: ImageFeatures
)

/** A found coaster, scored by its best matching photo. */
data class CoasterMatch(
    val coaster: Coaster,
    val photo: Uri,
    val score: Int
)

data class PhotoSearchResult(
    /** Best first, at most k, only coasters with at least one match and a score of at least the threshold. */
    val matches: List<CoasterMatch>,
    val queryKeypoints: Int,
    val extractMs: Long,
    val searchMs: Long
)

/** Brute force search: compares the query photo with every photo of the collection. */
class PhotoSearchEngine(
    private val extractor: FeatureExtractor,
    private val featureDao: FeatureDao,
    private val coasterRepository: CoasterRepository
) {

    suspend fun search(photo: Uri, config: SearchConfig): PhotoSearchResult {
        val collection = loadCollection(config.method)

        val extractStart = System.nanoTime()
        val query = withContext(Dispatchers.Default) { extractor.extract(photo, config.method) }
        val searchStart = System.nanoTime()
        val scores = countMatches(query, collection, config.method, listOf(config.ratio)).map { it[0] }
        val matches = bestPerCoaster(collection, scores)
            .filter { it.score >= config.threshold }
            .take(config.k)
        val end = System.nanoTime()

        return PhotoSearchResult(
            matches = matches,
            queryKeypoints = query.count,
            extractMs = (searchStart - extractStart) / NANOS_IN_MS,
            searchMs = (end - searchStart) / NANOS_IN_MS
        )
    }

    /**
     * Features of all photos of undeleted coasters that the [FeatureIndexer] has already computed.
     */
    suspend fun loadCollection(method: FeatureMethod): List<CollectionPhoto> {
        val owners = photoOwners()
        // One photo at a time, loading all rows at once would need twice the memory
        return featureDao.getPhotos(method).mapNotNull { photo ->
            val coaster = owners[photo] ?: return@mapNotNull null
            val features = featureDao.get(photo, method)?.toDomain() ?: return@mapNotNull null
            CollectionPhoto(photo, coaster, features)
        }
    }

    /**
     * Like [loadCollection], but extracts the features again with at most [maxKeypoints] keypoints instead of reading them
     * from the database. Takes the same photos, so the results differ only by the number of keypoints. Only for the benchmark,
     * extracting the whole collection takes seconds. Photos that fail to load are left out.
     */
    suspend fun extractCollection(method: FeatureMethod, maxKeypoints: Int): List<CollectionPhoto> {
        val owners = photoOwners()
        val photos = featureDao.getPhotos(method).filter { it in owners }
        return withContext(Dispatchers.Default) {
            photos.map { photo ->
                async {
                    try {
                        val features = extractor.extract(photo.toUri(), method, maxKeypoints = maxKeypoints)
                        CollectionPhoto(photo, owners.getValue(photo), features)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        Log.e(TAG, "Extracting $photo failed", e)
                        null
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    /** Coaster of every front and back photo in the collection. */
    private suspend fun photoOwners(): Map<String, Coaster> {
        val owners = HashMap<String, Coaster>()
        coasterRepository.getUndeletedCoastersList().first().forEach { coaster ->
            listOf(coaster.frontUri, coaster.backUri)
                .map { it.toString() }
                .filter { it.isNotEmpty() }
                .forEach { owners[it] = coaster }
        }
        return owners
    }

    /**
     * Compares the query with all photos in parallel, one coroutine per photo.
     * result[p][r] is the number of Lowe couples with photo p and ratio r.
     */
    suspend fun countMatches(
        query: ImageFeatures,
        collection: List<CollectionPhoto>,
        method: FeatureMethod,
        ratios: List<Float>
    ): List<IntArray> = withContext(Dispatchers.Default) {
        collection.map { photo ->
            async { PhotoMatcher.countMatches(query.descriptors, photo.features.descriptors, method, ratios) }
        }.awaitAll()
    }

    /**
     * A coaster score is the the best score form all it's photos.
     */
    fun bestPerCoaster(collection: List<CollectionPhoto>, scores: List<Int>): List<CoasterMatch> {
        return collection.indices
            .filter { scores[it] > 0 }
            .groupBy { collection[it].coaster.coasterId }
            .map { (_, photos) ->
                val best = photos.maxBy { scores[it] }
                CoasterMatch(collection[best].coaster, collection[best].photo.toUri(), scores[best])
            }
            .sortedByDescending { it.score }
    }

    private companion object {
        const val TAG = "PhotoSearchEngine"
        const val NANOS_IN_MS = 1_000_000L
    }
}
