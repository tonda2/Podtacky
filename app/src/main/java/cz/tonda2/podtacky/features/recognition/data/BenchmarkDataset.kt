package cz.tonda2.podtacky.features.recognition.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import cz.tonda2.podtacky.features.coaster.domain.Coaster
import cz.tonda2.podtacky.features.recognition.domain.BenchmarkPhoto
import cz.tonda2.podtacky.features.recognition.domain.QueryCondition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Test photos for the benchmark and its results, in Android/data/cz.tonda2.podtacky/files/benchmark,
 * so they can be copied to a computer over USB or adb. What a photo shows is in its name, see [BenchmarkPhoto].
 * A new photo is unassigned, the user then picks the coaster that is on it.
 */
class BenchmarkDataset(
    private val context: Context,
    private val extractor: FeatureExtractor
) {

    val directory: File
        get() = File(context.getExternalFilesDir(null), "benchmark").apply { mkdirs() }

    val resultsDirectory: File
        get() = File(directory, "results").apply { mkdirs() }

    /** Oldest first. */
    fun photos(): List<BenchmarkPhoto> {
        return directory.listFiles().orEmpty()
            .mapNotNull { BenchmarkPhoto.parse(it.name) }
            .sortedBy { it.time }
    }

    fun file(photo: BenchmarkPhoto) = File(directory, photo.fileName)

    /** Where the camera saves a new photo before [add] stores it. */
    fun captureUri(): Uri = uriFor(File(directory, CAPTURE_FILE_NAME))

    fun deleteCapture() {
        File(directory, CAPTURE_FILE_NAME).delete()
    }

    fun uriFor(file: File): Uri = FileProvider.getUriForFile(context, FILE_PROVIDER, file)

    /**
     * Stores the photo as unassigned, rotated by EXIF and downscaled:
     * the full camera resolution isn't needed and takes a lot of space.
     */
    suspend fun add(source: Uri) = withContext(Dispatchers.IO) {
        val bitmap = extractor.loadBitmap(source, SAVED_MAX_SIDE)
        val target = File(directory, BenchmarkPhoto.unassignedFileName(uniqueTime()))
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        bitmap.recycle()
    }

    fun assignCoaster(photo: BenchmarkPhoto, coaster: Coaster, condition: QueryCondition) {
        val key = photoKey(coaster) ?: throw IllegalArgumentException("Coaster ${coaster.coasterId} has no photo")
        rename(photo, BenchmarkPhoto.queryFileName(condition, photo.time, key))
    }

    fun assignNegative(photo: BenchmarkPhoto) {
        rename(photo, BenchmarkPhoto.negativeFileName(photo.time))
    }

    fun delete(photo: BenchmarkPhoto) {
        file(photo).delete()
    }

    private fun rename(photo: BenchmarkPhoto, fileName: String) {
        if (fileName == photo.fileName) return
        check(file(photo).renameTo(File(directory, fileName))) { "Renaming ${photo.fileName} to $fileName failed" }
    }

    /** Several photos added within the same millisecond still get different names. */
    private fun uniqueTime(): Long {
        val used = photos().map { it.time }.toSet()
        var time = System.currentTimeMillis()
        while (time in used) time++
        return time
    }

    companion object {
        /** Maps the photo keys used in benchmark file names to coasters of the collection. */
        fun coastersByKey(coasters: List<Coaster>): Map<String, Coaster> {
            val result = HashMap<String, Coaster>()
            coasters.forEach { coaster ->
                listOf(coaster.frontUri, coaster.backUri)
                    .filter { it.toString().isNotEmpty() }
                    .mapNotNull { BenchmarkPhoto.photoKey(it.lastPathSegment) }
                    .forEach { result[it] = coaster }
            }
            return result
        }

        /** The front photo identifies the coaster, the back one if there is no front. */
        fun photoKey(coaster: Coaster): String? {
            val photo = listOf(coaster.frontUri, coaster.backUri).firstOrNull { it.toString().isNotEmpty() }
            return BenchmarkPhoto.photoKey(photo?.lastPathSegment)
        }

        private const val CAPTURE_FILE_NAME = "capture.tmp"
        private const val FILE_PROVIDER = "cz.tonda2.podtacky.provider"
        /** Enough for experiments with the extraction resolution, those go up to 1000 px. */
        private const val SAVED_MAX_SIDE = 2000
        private const val JPEG_QUALITY = 95
    }
}
