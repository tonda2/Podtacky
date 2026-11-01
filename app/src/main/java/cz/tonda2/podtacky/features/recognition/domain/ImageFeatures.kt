package cz.tonda2.podtacky.features.recognition.domain

enum class FeatureMethod { SIFT, KAZE, AKAZE, BRISK, ORB }

/**
 * Keypoints found in one photo, strongest first.
 * Keypoint i lies at (xs[i], ys[i]) in the downscaled photo and its descriptor is row i of [descriptors].
 */
class ImageFeatures(
    val xs: FloatArray,
    val ys: FloatArray,
    val descriptors: Descriptors
) {
    val count: Int
        get() = xs.size
}

/** Descriptors of all keypoints stored row by row in one array, [size] values per row. */
sealed class Descriptors(val size: Int)

/** SIFT (values 0–255, compared by L2 distance), AKAZE, BRISK and ORB (bits, compared by Hamming distance). */
class ByteDescriptors(size: Int, val data: ByteArray) : Descriptors(size)

/** KAZE, compared by L2 distance. */
class FloatDescriptors(size: Int, val data: FloatArray) : Descriptors(size)
