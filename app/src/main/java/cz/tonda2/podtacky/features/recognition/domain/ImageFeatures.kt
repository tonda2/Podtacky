package cz.tonda2.podtacky.features.recognition.domain

enum class FeatureMethod { SIFT, KAZE, AKAZE, BRISK, ORB }

/**
 * Keypoints found in one photo, strongest first.
 * Keypoint i lies at (xs[i], ys[i]) in the downscaled photo and its descriptor is descriptors.data[i].
 */
class ImageFeatures(
    val xs: FloatArray,
    val ys: FloatArray,
    val descriptors: Descriptors
) {
    val count: Int
        get() = xs.size
}

/** Descriptors of all keypoints, one array per keypoint. */
sealed class Descriptors

/** SIFT (values 0–255, compared by L2 distance), AKAZE, BRISK and ORB (bits, compared by Hamming distance). */
class ByteDescriptors(val data: Array<ByteArray>) : Descriptors()

/** KAZE, compared by L2 distance. */
class FloatDescriptors(val data: Array<FloatArray>) : Descriptors()

/** Descriptors as floats for the L2 distance, SIFT bytes become 0–255. */
fun Descriptors.toFloatArray(): Array<FloatArray> = when (this) {
    is ByteDescriptors -> Array(data.size) { i -> FloatArray(data[i].size) { (data[i][it].toInt() and 0xFF).toFloat() } }
    is FloatDescriptors -> data
}
