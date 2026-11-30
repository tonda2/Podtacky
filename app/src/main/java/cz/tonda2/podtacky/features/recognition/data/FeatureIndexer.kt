package cz.tonda2.podtacky.features.recognition.data

import android.util.Log
import androidx.core.net.toUri
import cz.tonda2.podtacky.features.coaster.data.CoasterRepository
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Keeps features of all collection photos in the [FeatureDatabase], for all methods. */
class FeatureIndexer(
    private val coasterRepository: CoasterRepository,
    private val extractor: FeatureExtractor,
    private val featureDao: FeatureDao
) {

    /** Uris of front and back photos of all coasters in the collection. */
    fun collectionPhotos(): Flow<Set<String>> {
        return coasterRepository.getUndeletedCoastersList()
            .map { coasters ->
                coasters.flatMap { listOf(it.frontUri, it.backUri) }
                    .map { it.toString() }
                    .filter { it.isNotEmpty() }
                    .toSet()
            }
            .distinctUntilChanged()
    }

    /** Runs as long as the app, every change of the collection photos starts a new [sync]. */
    suspend fun run() {
        collectionPhotos().collectLatest { photos -> sync(photos) }
    }

    /** Deletes features of photos that are not in [photos] and extracts the missing ones. */
    suspend fun sync(photos: Set<String>) {
        (featureDao.getAllPhotos().toSet() - photos).forEach { featureDao.delete(it) }

        for (method in FeatureMethod.entries) {
            val missing = photos - featureDao.getPhotos(method).toSet()
            for (photo in missing) {
                val features = try {
                    extractor.extract(photo.toUri(), method)
                } catch (e: Exception) {
                    Log.e("FeatureIndexer", "$method extraction failed for $photo", e)
                    continue
                }
                featureDao.insert(features.toDb(photo, method))
            }
        }
    }
}
